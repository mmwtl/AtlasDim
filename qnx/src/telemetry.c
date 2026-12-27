/*
 * Read-only Bosch telemetry client for the AtlasDim scene.
 * Property IDs, the LCM request and the vendor ABI were identified from GVision 1.8.
 * The application speaks only to the QNX vehicle APIs and answers on its terminal.
 */
#ifdef ATLAS_QNX_CROSS
#include "qnx_libc.h"
#else
#include <dlfcn.h>
#include <poll.h>
#include <stdio.h>
#include <stdlib.h>
#include <stdatomic.h>
#include <string.h>
#include <time.h>
#include <unistd.h>
#endif

#include <limits.h>
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

#define MISSING INT_MIN
#define VEHICLE_TOOL "_ZN5bosch8platform7vehicle11VehicleTool"

enum { RPM_INDEX = 4 };
static const int properties[] = {0x21401a01, 0x21403204, 0x11600301, 0x11600304, 0x21401da3};
static bool rpm_enabled;
static int values[] = {MISSING, MISSING, MISSING, MISSING};

static uint64_t now_ms(void)
{
    struct timespec time;
    if (clock_gettime(CLOCK_MONOTONIC, &time) != 0) {
        return 0;
    }
    return (uint64_t)time.tv_sec * 1000 + (uint64_t)time.tv_nsec / 1000000;
}

/* On this AArch64 libc++ ABI, a vector of int32_t or float is three pointers.
 * The value vector returned by the getters belongs to the caller. */
struct vector {
    const void *begin;
    const void *end;
    const void *capacity;
};

typedef void (*property_changed)(const void *value, int type);
static struct {
    void *(*instance)(void);
    void (*release)(void);
    int (*type)(void *, int);
    int (*read_int)(void *, int, struct vector *);
    int (*read_float)(void *, int, struct vector *);
    int (*subscribe)(void *, property_changed, const struct vector *, void (*)(int, int));
    void (*unsubscribe)(void *, property_changed, const struct vector *);
    void (*delete_buffer)(const void *);
    void *client;
    bool subscribed;
    uint64_t retry_at;
} vehicle;

static struct vector subscription = {properties, properties + RPM_INDEX, properties + RPM_INDEX};

static void property_update(const void *value, int type)
{
    /* The subscription activates the native cache. The main thread reads it with typed getters. */
    (void)value;
    (void)type;
}

static void property_status(int property, int status)
{
    (void)property;
    (void)status;
}

static void vehicle_open(void)
{
    void *lib = dlopen("/lib64/libVehicleToolClient.so", RTLD_NOW | RTLD_GLOBAL);
    void *cxx = dlopen("libc++.so.1", RTLD_NOW);
    if (!lib || !cxx) {
        return;
    }
    vehicle.type = dlsym(lib, VEHICLE_TOOL "15getPropertyTypeEi");
    vehicle.read_int = dlsym(lib, VEHICLE_TOOL "16getInt32PropertyEiRNSt3__16vectorIiNS3_9allocatorIiEEEE");
    vehicle.read_float = dlsym(lib, VEHICLE_TOOL "16getFloatPropertyEiRNSt3__16vectorIfNS3_9allocatorIfEEEE");
    vehicle.subscribe = dlsym(lib, VEHICLE_TOOL "9subscribeEPFvNS1_16VehiclePropValueENS1_12PropertyTypeEENSt3__16vectorIiNS7_9allocatorIiEEEEPFviNS1_21VehiclePropertyStatusEE");
    vehicle.unsubscribe = dlsym(lib, VEHICLE_TOOL "11unsubscribeEPFvNS1_16VehiclePropValueENS1_12PropertyTypeEENSt3__16vectorIiNS7_9allocatorIiEEEE");
    vehicle.release = dlsym(lib, VEHICLE_TOOL "14removeInstanceEv");
    vehicle.delete_buffer = dlsym(cxx, "_ZdlPv");
    if (vehicle.type && vehicle.read_int && vehicle.read_float && vehicle.subscribe
            && vehicle.unsubscribe && vehicle.release && vehicle.delete_buffer) {
        vehicle.instance = dlsym(lib, VEHICLE_TOOL "11getInstanceEv");
    }
}

static int read_property(int index)
{
    int property = properties[index];
    int type = vehicle.type(vehicle.client, property);
    if (index == RPM_INDEX && type != 3) {
        return MISSING; /* G636 engine speed is int32, 0.5 rpm/unit. */
    }
    if (type != 3 && type != 5) { /* Bosch PropertyType: int32 = 3, float = 5. */
        return MISSING;
    }
    struct vector buffer = {0};
    int ok = (type == 3 ? vehicle.read_int : vehicle.read_float)(vehicle.client, property, &buffer);
    int value = MISSING;
    if (ok && buffer.begin && (uintptr_t)buffer.end - (uintptr_t)buffer.begin == 4
            && (uintptr_t)buffer.capacity >= (uintptr_t)buffer.end) {
        if (type == 3) {
            value = *(const int32_t *)buffer.begin;
        } else {
            float reading = *(const float *)buffer.begin;
            if (reading >= -40 && reading <= 250) {
                value = index < 2 ? (int)reading
                        : (int)(reading + (reading < 0 ? -0.5f : 0.5f));
            }
        }
    }
    if (buffer.begin) {
        vehicle.delete_buffer(buffer.begin);
    }
    return value;
}

static void vehicle_sample(uint64_t now)
{
    static uint64_t temperature_at, gear_at;
    if (!vehicle.instance) {
        return;
    }
    if (!vehicle.subscribed && now >= vehicle.retry_at) {
        vehicle.retry_at = now + 5000;
        if (!vehicle.client) {
            vehicle.client = vehicle.instance();
        }
        if (vehicle.client) {
            vehicle.subscribed = vehicle.subscribe(vehicle.client, property_update,
                    &subscription, property_status) != 0;
        }
    }
    if (vehicle.client) {
        if (now >= gear_at) {
            values[0] = read_property(0);
            values[1] = read_property(1);
            gear_at = now + 500;
        }
        if (now >= temperature_at) {
            values[2] = read_property(2);
            values[3] = read_property(3);
            temperature_at = now + 5000;
        }
    }
}

/* OneOS ships a vendor FDBus C ABI. Its callback layout and invoke qos argument differ
 * from the public FDBus C API. Check the observed implementation before making calls. */
struct lcm_reply {
    int sid;
    int code;
    const uint8_t *data;
    int size;
    int status;
    const void *buffer;
    uintptr_t token;
};

struct lcm_handlers {
    void (*online)(void *, int, int);
    void (*offline)(void *, int);
    void (*reply)(void *, const struct lcm_reply *);
    void (*get_event)(void);
    void (*broadcast)(void);
};

struct lcm_subscription {
    int code;
    const char *topic;
};

enum { LCM_REGISTER = 0x301, LCM_UNREGISTER = 0x302, LCM_VOLTAGE = 87, LCM_QOS = 5 };

static struct {
    void *client;
    int (*invoke)(void *, int, const uint8_t *, int, int, int, uintptr_t, const char *);
    int (*subscribe)(void *, const struct lcm_subscription *, int, int);
    void (*destroy)(void *);
    int sid; /* Used only by the FDBus callbacks. */
    uint32_t connection_sequence;
    _Atomic(uint32_t) connection;
    _Atomic(bool) registered;
    atomic_uintptr_t pending;
    atomic_uint_fast64_t voltage;
    char name[48];
} lcm;

static void lcm_online(void *client, int sid, int qos)
{
    (void)client;
    (void)qos;
    if (atomic_load(&lcm.connection) && lcm.sid == sid) {
        return;
    }
    atomic_store(&lcm.connection, 0);
    atomic_store(&lcm.registered, false);
    atomic_store(&lcm.pending, 0);
    atomic_store(&lcm.voltage, 0);
    lcm.sid = sid;
    atomic_store(&lcm.connection, ++lcm.connection_sequence);
}

static void lcm_offline(void *client, int sid)
{
    (void)client;
    if (lcm.sid == sid) {
        atomic_store(&lcm.connection, 0);
        atomic_store(&lcm.registered, false);
        atomic_store(&lcm.pending, 0);
        atomic_store(&lcm.voltage, 0);
    }
}

static void lcm_response(void *client, const struct lcm_reply *reply)
{
    (void)client;
    /* OneOS reports an online SID of 0 and a reply SID of -1. Match the request token. */
    if (!reply) {
        return;
    }
    uintptr_t token = reply->token;
    int expected_code = (token & 1) ? LCM_VOLTAGE : LCM_REGISTER;
    if (!token || (token >> 32) != atomic_load(&lcm.connection)
            || reply->code != expected_code
            || !atomic_compare_exchange_strong(&lcm.pending, &token, 0)) {
        return;
    }
    if (reply->code == LCM_REGISTER && (reply->status == 0 || reply->status == -11)) {
        atomic_store(&lcm.registered, true);
    } else if (reply->code == LCM_VOLTAGE && reply->status == 0 && reply->data
            && reply->size >= 2 && reply->size <= 3 && reply->data[0] == 8) {
        unsigned int value = 0;
        for (int i = 1; i < reply->size; i++) {
            uint8_t byte = reply->data[i];
            value |= (unsigned int)(byte & 127) << (7 * (i - 1));
            if (!(byte & 128)) {
                if (i == reply->size - 1 && value >= 30 && value <= 300) {
                    atomic_store(&lcm.voltage, (now_ms() << 16) | value);
                }
                break;
            }
        }
    }
}

static uint64_t fingerprint(const void *symbol, size_t offset)
{
    if (!symbol) {
        return 0;
    }
    const uint8_t *bytes = (const uint8_t *)symbol + offset;
    uint64_t hash = UINT64_C(14695981039346656037);
    for (int i = 0; i < 32; i++) {
        hash = (hash ^ bytes[i]) * UINT64_C(1099511628211);
    }
    return hash;
}

static void lcm_open(void)
{
    void *lib = dlopen("/lib64/libfdbus-clib.so", RTLD_NOW | RTLD_GLOBAL);
    if (!lib) {
        return;
    }
    if (fingerprint(dlsym(lib, "_ZN8CCClient11onBroadcastERNSt3__110shared_ptrI8CBaseJobEE"), 0)
                    != UINT64_C(0x6aee756481a9aed5)
            || fingerprint(dlsym(lib, "_ZN8CCClient7onReplyERNSt3__110shared_ptrI8CBaseJobEE"), 0x124)
                    != UINT64_C(0x831c5ff8e2eefbf2)) {
        return;
    }
    int (*start)(void) = dlsym(lib, "fdb_start");
    void *(*create)(const char *, void *) = dlsym(lib, "fdb_client_create");
    void (*handlers)(void *, const struct lcm_handlers *) = dlsym(lib, "fdb_client_register_event_handle");
    int (*connect)(void *, const char *) = dlsym(lib, "fdb_client_connect");
    lcm.invoke = dlsym(lib, "fdb_client_invoke_async");
    lcm.subscribe = dlsym(lib, "fdb_client_subscribe");
    lcm.destroy = dlsym(lib, "fdb_client_destroy");
    if (!start || !create || !handlers || !connect || !lcm.invoke || !lcm.subscribe
            || !lcm.destroy || !start()) {
        return;
    }
    snprintf(lcm.name, sizeof(lcm.name), "atlasdim-telemetry-%d", (int)getpid());
    static const struct lcm_handlers callbacks = {lcm_online, lcm_offline, lcm_response, NULL, NULL};
    lcm.client = create(lcm.name, NULL);
    if (lcm.client) {
        handlers(lcm.client, &callbacks);
        if (!connect(lcm.client, "svc://com.bosch.cm.lcm")) {
            lcm.destroy(lcm.client);
            lcm.client = NULL;
        }
    }
}

static uint8_t *varint(uint8_t *out, unsigned int value)
{
    while (value >= 128) {
        *out++ = (uint8_t)(value | 128);
        value >>= 7;
    }
    *out++ = (uint8_t)value;
    return out;
}

static uint8_t *string_field(uint8_t *out, uint8_t tag, const char *text)
{
    size_t length = strlen(text);
    *out++ = tag;
    out = varint(out, (unsigned int)length);
    memcpy(out, text, length);
    return out + length;
}

static int lcm_registration(uint8_t *out, bool registering)
{
    uint8_t *end = string_field(out, 10, lcm.name);
    *end++ = 16;
    end = varint(end, (unsigned int)getpid());
    if (registering) {
        end = string_field(end, 26, "atlasdim-telemetry");
        *end++ = 32;
        *end++ = 0;
        *end++ = 40;
        *end++ = 4;
    }
    return (int)(end - out);
}

static int lcm_sample(uint64_t now)
{
    static uint64_t request_at;
    static uint32_t sequence;
    static uint32_t last_connection;
    uint32_t connection = atomic_load(&lcm.connection);
    if (!lcm.client || !connection) {
        return MISSING;
    }
    if (last_connection != connection) {
        request_at = 0;
        last_connection = connection;
    }
    bool registered = atomic_load(&lcm.registered);
    if (now >= request_at) {
        uint8_t payload[96] = {8, 12};
        int size = 2;
        if (!registered) {
            const struct lcm_subscription events[] = {
                {128, lcm.name}, {129, lcm.name}, {113, NULL},
            };
            lcm.subscribe(lcm.client, events, 3, LCM_QOS);
            size = lcm_registration(payload, true);
        }
        /* Identify the connection and request kind even if the vendor SID is missing. */
        uintptr_t token = ((uintptr_t)connection << 32) | ((++sequence << 1) | registered);
        atomic_store(&lcm.pending, token);
        if (connection != atomic_load(&lcm.connection)) {
            return MISSING;
        }
        int queued = lcm.invoke(lcm.client, registered ? LCM_VOLTAGE : LCM_REGISTER,
                payload, size, 2000, LCM_QOS, token, NULL);
        request_at = now + (registered && queued ? 10000 : 2500);
    }
    uint64_t voltage = atomic_load(&lcm.voltage);
    return connection == atomic_load(&lcm.connection) && voltage && now - (voltage >> 16) <= 30000
            ? (int)(voltage & 65535) : MISSING;
}

static void cleanup(void)
{
    if (vehicle.client) {
        if (vehicle.subscribed) {
            vehicle.unsubscribe(vehicle.client, property_update, &subscription);
        }
        vehicle.release();
    }
    if (lcm.client) {
        if (atomic_load(&lcm.registered)) {
            uint8_t payload[96];
            int length = lcm_registration(payload, false);
            lcm.invoke(lcm.client, LCM_UNREGISTER, payload, length, 500, LCM_QOS, 0, NULL);
        }
        /* The client destructor disconnects the session during prepareDestroy(). */
        lcm.destroy(lcm.client);
    }
}

static bool sample(void)
{
    uint64_t now = now_ms();
    int battery = lcm_sample(now);
    vehicle_sample(now);
    int rpm = rpm_enabled && vehicle.subscribed ? read_property(RPM_INDEX) : MISSING;
    int readings[] = {values[0], values[1], values[2], values[3], battery, rpm};
    char fields[6][16];
    for (int i = 0; i < (rpm_enabled ? 6 : 5); i++) {
        int value = readings[i];
        if (value == MISSING) {
            strcpy(fields[i], "-");
        } else {
            snprintf(fields[i], sizeof(fields[i]), "%d", value);
        }
    }
    char line[128];
    int length = snprintf(line, sizeof(line), "ATLASDIM_TLM1 %s %s %s %s %s%s%s\n",
            fields[0], fields[1], fields[2], fields[3], fields[4],
            rpm_enabled ? " " : "", rpm_enabled ? fields[5] : "");
    return write(1, line, (size_t)length) == length;
}

int main(int argc, char **argv)
{
    rpm_enabled = argc == 2 && strlen(argv[1]) == 5 && !memcmp(argv[1], "--rpm", 5);
    if (rpm_enabled) {
        subscription.end = subscription.capacity = properties + RPM_INDEX + 1;
    }
    /* Bound time in vendor calls even if the terminal goes away during a call. */
    alarm(12);
    vehicle_open();
    lcm_open();
    int status = 0;
    static const char ready[] = "ATLASDIM_TELEMETRY_READY\n";
    if (write(1, ready, sizeof(ready) - 1) != sizeof(ready) - 1) {
        status = 1;
        goto done;
    }
    struct pollfd input = {0, POLLIN, 0};
    char command[16];
    unsigned int length = 0;
    while (poll(&input, 1, 6000) > 0) {
        char bytes[16];
        long count = read(0, bytes, sizeof(bytes));
        if (count <= 0) {
            break;
        }
        for (long i = 0; i < count; i++) {
            if (bytes[i] == '\r' || bytes[i] == '\n') {
                if (length == 6 && memcmp(command, "sample", 6) == 0) {
                    alarm(12);
                    if (!sample()) {
                        goto done;
                    }
                }
                length = 0;
            } else if (length < sizeof(command)) {
                command[length++] = bytes[i];
            }
        }
    }
done:
    alarm(3);
    cleanup();
    /* FDBus workers may still be running when global destructors start. */
    _exit(status);
}
