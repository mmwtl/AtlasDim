/* QNX Screen ABI on G636, verified against the calls in ghudbridgelited-dim.
 * Use the same properties in the host test with a mock Screen implementation. */
enum {
    ALPHA_MODE = 1, BUFFER_SIZE = 5, DISPLAY = 11, FORMAT = 14, POINTER = 34, POSITION = 35,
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
static void *context, *selected;
static Plane base, overlay;
enum { MASK_PLANES = 17 }; // Black backing, then up to sixteen static windows on dpy-2.
static Plane masks[MASK_PLANES];
static void render_background(uint8_t *buffer, int stride);
static void render_effects(uint8_t *buffer, int stride, double seconds);

static void close_windows(void) {
    for (int i = MASK_PLANES - 1; i >= 0; --i) {
        if (masks[i].handle) screen_destroy_window(masks[i].handle);
        masks[i] = (Plane){0};
    }
    if (base.handle) screen_destroy_window(base.handle);
    if (overlay.handle) screen_destroy_window(overlay.handle);
    if (context) screen_destroy_context(context);
    base = overlay = (Plane){0};
    context = selected = NULL;
}

static int create_plane(Plane *plane, Bounds area, int order, int transparency, int alpha_mode,
        int single_pixel) {
    int size[] = {area.w, area.h}, position[] = {area.x, area.y}, actual[2];
    int pixel[] = {1, 1};
    if (screen_create_window(&plane->handle, context)) return 0;
    void *window = plane->handle;
    if (screen_set_window_property_iv(window, USAGE, &(int){6}) ||
        screen_set_window_property_iv(window, FORMAT, &(int){8}) ||
        screen_set_window_property_iv(window, TRANSPARENCY, &transparency) ||
        (alpha_mode >= 0 && screen_set_window_property_iv(window, ALPHA_MODE, &alpha_mode)) ||
        screen_set_window_property_pv(window, DISPLAY, &selected) ||
        (single_pixel && screen_set_window_property_iv(window, BUFFER_SIZE, pixel)) ||
        screen_set_window_property_iv(window, SIZE, size) ||
        screen_set_window_property_iv(window, POSITION, position) ||
        screen_create_window_buffers(window, plane == &base || plane == &overlay ? 2 : 1) ||
        screen_set_window_property_iv(window, ZORDER, &order) ||
        (single_pixel && (screen_get_window_property_iv(window, SIZE, actual) ||
                actual[0] != area.w || actual[1] != area.h)) ||
        screen_get_window_property_iv(window, BUFFER_SIZE, actual) ||
        actual[0] != (single_pixel ? 1 : area.w) || actual[1] != (single_pixel ? 1 : area.h)) return 0;
    if (alpha_mode >= 0 && (screen_get_window_property_iv(window, ALPHA_MODE, actual) ||
            actual[0] != alpha_mode)) return 0;
    if (transparency == 0 && (screen_get_window_property_iv(window, TRANSPARENCY, actual) ||
            actual[0] != transparency)) return 0;
    return 1;
}

static int select_display(void) {
    void *displays[16];
    int count, id;
    if (screen_create_context(&context, 0) ||
        screen_get_context_property_iv(context, DISPLAY_COUNT, &count) || count < 1 || count > 16 ||
        screen_get_context_property_pv(context, DISPLAYS, displays)) return 0;
    for (int i = 0; i < count; ++i) {
        if (displays[i] && !screen_get_display_property_iv(displays[i], DISPLAY_ID, &id) &&
            id == display) selected = displays[i];
    }
    return selected != NULL;
}

static int post_plane(Plane *plane, Bounds area, int mask_alpha, double seconds) {
    void *window = plane->handle;
    void *buffers[2] = {NULL}, *pixels = NULL, *target = NULL;
    int id, stride, rect[] = {0, 0, area.w, area.h};
    if (screen_get_window_property_pv(window, DISPLAY, &target) || !target ||
        screen_get_display_property_iv(target, DISPLAY_ID, &id) || id != display ||
        screen_get_window_property_pv(window, RENDER_BUFFERS, buffers) || !buffers[0] ||
        screen_get_buffer_property_pv(buffers[0], POINTER, &pixels) || !pixels ||
        screen_get_buffer_property_iv(buffers[0], STRIDE, &stride) ||
        stride < area.w*4 || stride > 65536) return 0;
    if (mask_alpha >= 0) {
        for (int y = 0; y < area.h; ++y) {
            uint8_t *row = (uint8_t *)pixels + y*stride;
            memset(row, 0, area.w*4);
            for (int x = 0; x < area.w; ++x) row[x*4+3] = mask_alpha;
        }
    } else if (plane == &base) render_background(pixels, stride);
    else render_effects(pixels, stride, seconds);
    if (!plane->visible && screen_set_window_property_iv(window, VISIBLE, &(int){1})) return 0;
    plane->visible = 1;
    return !screen_post_window(window, buffers[0], 1, rect, 0);
}

static int post_frame(Plane *plane, double seconds) {
    return post_plane(plane, box, -1, seconds);
}

/* Wire IDs match SceneConfig. No OVERLAY usage or explicit hardware pipeline.
 * SOURCE is confined to the middle half, with the control visible around it. */
static int open_masks(int mode) {
    enum { SINGLE = 1, FOUR, TUNED, STRAIGHT, PREMULTIPLIED, SOURCE_CENTER, EIGHT, SIXTEEN };
    static const int tuned[] = {255, 120, 96, 78, 66, 57, 51, 46, 42, 38, 35, 32, 30, 28, 27, 25, 24};
    int count = 2;
    if (mode == FOUR || mode == TUNED) count = 5;
    if (mode == SOURCE_CENTER) count = 3;
    if (mode == EIGHT) count = 9;
    if (mode == SIXTEEN) count = MASK_PLANES;
    if (display != 2 || mode < SINGLE || mode > SIXTEEN || z + count - 1 > 100 ||
            (mode == SOURCE_CENTER && (box.w < 2 || box.h < 2))) return 0;
    for (int i = 0; i < count; ++i) {
        Bounds area = box;
        int source_center = mode == SOURCE_CENTER && i == 2;
        int alpha = mode == TUNED || mode == EIGHT || mode == SIXTEEN
                ? tuned[i] : i == 0 ? 255 : 120;
        int alpha_mode = i == 1 && (mode == STRAIGHT || mode == PREMULTIPLIED)
                ? mode - STRAIGHT : -1;
        if (source_center) {
            area.w /= 2;
            area.h /= 2;
            area.x += (box.w - area.w)/2;
            area.y += (box.h - area.h)/2;
            alpha = 0;
        }
        if (!create_plane(&masks[i], area, z+i, source_center ? 0 : 3, alpha_mode,
                mode == SIXTEEN)) return 0;
        // Screen scales the single pixel to SIZE. Only the buffer belongs in the dirty rect.
        if (mode == SIXTEEN) area.w = area.h = 1;
        if (!post_plane(&masks[i], area, alpha, 0)) return 0;
    }
    return 1;
}
