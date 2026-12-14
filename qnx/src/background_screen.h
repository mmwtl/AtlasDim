/* QNX Screen ABI on G636, verified against the calls in ghudbridgelited-dim.
 * Use the same properties in the host test with a mock Screen implementation. */
enum {
    BUFFER_SIZE = 5, DISPLAY = 11, FORMAT = 14, POINTER = 34, POSITION = 35,
    RENDER_BUFFERS = 37, SIZE = 40, STRIDE = 44, TRANSPARENCY = 46, USAGE = 48,
    VISIBLE = 51, ZORDER = 54, DISPLAY_COUNT = 59, DISPLAYS = 60, DISPLAY_ID = 87
};
int screen_create_context(void **, int);
int screen_get_context_property_iv(void *, int, int *);
int screen_get_context_property_pv(void *, int, void **);
int screen_get_display_property_iv(void *, int, int *);
int screen_create_window(void **, void *);
int screen_set_window_property_iv(void *, int, const int *);
int screen_set_window_property_pv(void *, int, void **);
int screen_create_window_buffers(void *, int);
int screen_get_window_property_iv(void *, int, int *);
int screen_get_window_property_pv(void *, int, void **);
int screen_get_buffer_property_iv(void *, int, int *);
int screen_get_buffer_property_pv(void *, int, void **);
int screen_post_window(void *, void *, int, const int *, int);
int screen_destroy_window(void *);
int screen_destroy_context(void *);

typedef struct { void *handle; int visible; } Plane;
static void *context;
static Plane base, overlay;
static void render_background(uint8_t *buffer, int stride);
static void render_effects(uint8_t *buffer, int stride, double seconds);

static void close_windows(void) {
    if (overlay.handle) screen_destroy_window(overlay.handle);
    if (base.handle) screen_destroy_window(base.handle);
    if (context) screen_destroy_context(context);
    base = overlay = (Plane){0};
    context = NULL;
}

static int create_plane(Plane *plane, void *selected, int order) {
    int size[] = {box.w, box.h}, position[] = {box.x, box.y}, actual[2];
    if (screen_create_window(&plane->handle, context)) return 0;
    void *window = plane->handle;
    if (screen_set_window_property_iv(window, USAGE, &(int){6}) ||
        screen_set_window_property_iv(window, FORMAT, &(int){8}) ||
        screen_set_window_property_iv(window, TRANSPARENCY, &(int){3}) ||
        screen_set_window_property_pv(window, DISPLAY, &selected) ||
        screen_set_window_property_iv(window, SIZE, size) ||
        screen_set_window_property_iv(window, POSITION, position) ||
        screen_create_window_buffers(window, 2) ||
        screen_set_window_property_iv(window, ZORDER, &order) ||
        screen_get_window_property_iv(window, BUFFER_SIZE, actual) ||
        actual[0] != box.w || actual[1] != box.h) return 0;
    return 1;
}

static int open_windows(void) {
    void *displays[16], *selected = NULL;
    int count, id;
    if (screen_create_context(&context, 0) ||
        screen_get_context_property_iv(context, DISPLAY_COUNT, &count) || count < 1 || count > 16 ||
        screen_get_context_property_pv(context, DISPLAYS, displays)) return 0;
    for (int i = 0; i < count; ++i) {
        if (displays[i] && !screen_get_display_property_iv(displays[i], DISPLAY_ID, &id) &&
            id == display) selected = displays[i];
    }
    return selected && create_plane(&base, selected, z) && create_plane(&overlay, selected, z+1);
}

static int post_frame(Plane *plane, double seconds) {
    void *window = plane->handle;
    void *buffers[2] = {NULL}, *pixels = NULL, *target = NULL;
    int id, stride, rect[] = {0, 0, box.w, box.h};
    if (screen_get_window_property_pv(window, DISPLAY, &target) || !target ||
        screen_get_display_property_iv(target, DISPLAY_ID, &id) || id != display ||
        screen_get_window_property_pv(window, RENDER_BUFFERS, buffers) || !buffers[0] ||
        screen_get_buffer_property_pv(buffers[0], POINTER, &pixels) || !pixels ||
        screen_get_buffer_property_iv(buffers[0], STRIDE, &stride) ||
        stride < box.w*4 || stride > 65536) return 0;
    if (plane == &base) render_background(pixels, stride);
    else render_effects(pixels, stride, seconds);
    if (!plane->visible && screen_set_window_property_iv(window, VISIBLE, &(int){1})) return 0;
    plane->visible = 1;
    return !screen_post_window(window, buffers[0], 1, rect, 0);
}
