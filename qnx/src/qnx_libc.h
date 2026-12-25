#ifndef ATLASDIM_QNX_LIBC_H
#define ATLASDIM_QNX_LIBC_H

#include <stddef.h>
#include <stdint.h>

typedef _Atomic(int) atomic_int;
typedef _Atomic(uintptr_t) atomic_uintptr_t;
typedef _Atomic(uint64_t) atomic_uint_fast64_t;
#define atomic_load(pointer) __c11_atomic_load(pointer, __ATOMIC_SEQ_CST)
#define atomic_store(pointer, value) __c11_atomic_store(pointer, value, __ATOMIC_SEQ_CST)
#define atomic_compare_exchange_strong(pointer, expected, value) \
    __c11_atomic_compare_exchange_strong(pointer, expected, value, __ATOMIC_SEQ_CST, __ATOMIC_SEQ_CST)

/* QNX 7 AArch64 declarations for the fallback build without an installed SDP. */
enum { RTLD_NOW = 2, RTLD_GLOBAL = 0x100, CLOCK_MONOTONIC = 2, POLLIN = 1 };

struct pollfd {
    int fd;
    short events;
    short revents;
};

struct timespec {
    long tv_sec;
    long tv_nsec;
};

void *dlopen(const char *file, int flags);
void *dlsym(void *handle, const char *name);
int poll(struct pollfd *fds, unsigned int count, int timeout);
int clock_gettime(int clock, struct timespec *time);
_Noreturn void _exit(int status);
unsigned int alarm(unsigned int seconds);
long read(int fd, void *buffer, size_t count);
long write(int fd, const void *buffer, size_t count);
int getpid(void);
int snprintf(char *buffer, size_t size, const char *format, ...);
int memcmp(const void *first, const void *second, size_t size);
void *memcpy(void *destination, const void *source, size_t size);
void *memset(void *destination, int byte, size_t size);
size_t strlen(const char *string);
char *strcpy(char *destination, const char *source);

#endif
