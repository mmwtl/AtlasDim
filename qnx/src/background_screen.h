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
    if (base.handle) screen_destroy_window(base.handle);
    if (overlay.handle) screen_destroy_window(overlay.handle);
    for (int i = MASK_PLANES - 1; i >= 0; --i) {
        if (masks[i].handle) screen_destroy_window(masks[i].handle);
        masks[i] = (Plane){0};
    }
    if (context) screen_destroy_context(context);
    base = overlay = (Plane){0};
    context = selected = NULL;
}

static int create_plane(Plane *plane, Bounds area, int order, int transparency, int alpha_mode,
        int scale) {
    int size[] = {area.w, area.h}, position[] = {area.x, area.y}, actual[2];
    int pixel[] = {area.w, area.h};
    if (scale == 1) pixel[0] = pixel[1] = 1;
    if (scale > 1) { pixel[0] /= scale; pixel[1] /= scale; }
    if (screen_create_window(&plane->handle, context)) return 0;
    void *window = plane->handle;
    if (screen_set_window_property_iv(window, USAGE, &(int){6}) ||
        screen_set_window_property_iv(window, FORMAT, &(int){8}) ||
        screen_set_window_property_iv(window, TRANSPARENCY, &transparency) ||
        (alpha_mode >= 0 && screen_set_window_property_iv(window, ALPHA_MODE, &alpha_mode)) ||
        screen_set_window_property_pv(window, DISPLAY, &selected) ||
        (scale && screen_set_window_property_iv(window, BUFFER_SIZE, pixel)) ||
        screen_set_window_property_iv(window, SIZE, size) ||
        screen_set_window_property_iv(window, POSITION, position) ||
        screen_create_window_buffers(window, plane == &base || plane == &overlay ? 2 : 1) ||
        screen_set_window_property_iv(window, ZORDER, &order) ||
        (scale && (screen_get_window_property_iv(window, SIZE, actual) ||
                actual[0] != area.w || actual[1] != area.h)) ||
        screen_get_window_property_iv(window, BUFFER_SIZE, actual) ||
        actual[0] != pixel[0] || actual[1] != pixel[1]) return 0;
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

/* Static coverage of ClusterGauge. Both gauges may cover the same pixel.
 * The 16 SOURCE_OVER passes amplify small alpha values, so soften the edge quadratically. */
enum { LOCAL_FIRST = 9, LOCAL_LAST = 14, SCALE = 4 };
typedef struct { int32_t x, y, percent, orientation; } GaugePlacement;
static GaugePlacement placements[2];
static Bounds gauge_area;
static const uint8_t *contour;

static int contour_pixel(int x, int y) {
    if (z == 3 && x >= CITYRAY_PRND_X && x < CITYRAY_PRND_X + CITYRAY_PRND_W && y >= CITYRAY_PRND_Y) return 0;
    int index = y * MAX_W + x;
    return (contour[index / 8] >> (index % 8)) & 1;
}

// Only allocate full-resolution buffers over the occupied rectangle.
static int contour_bounds(void) {
    int left = MAX_W, right = -1, top = MAX_H, bottom = -1;
    for (int y = 0; y < MAX_H; ++y) {
        for (int x = 0; x < MAX_W; ++x) {
            if (!contour_pixel(x, y)) continue;
            if (x < left) left = x;
            if (x > right) right = x;
            if (y < top) top = y;
            bottom = y;
        }
    }
    if (right < left) return 0;
    gauge_area = (Bounds){left, top, right-left+1, bottom-top+1};
    return 1;
}

static float smaller(float a, float b) { return a < b ? a : b; }
static int gauge_coverage(int style, float x, float y, int alpha, int speed) {
    GaugePlacement p = placements[speed];
    float u = (x - (speed ? MAX_W-p.x : p.x))*100/p.percent;
    float v = (y-p.y)*100/p.percent;
    // Cityray uses a 0.9 scale around its own gauge centres.
    if (z == 3) {
        u /= .9f;
        v /= .9f;
    }
    int column = style == 2 || style == 4 || style == 5;
    // Invert GaugeLayout.transform and ClusterGauge's chord rotation (23.75 degrees).
    if (p.orientation & 1) {
        float a = (p.orientation & 2 ? -v : v)/.60f - (style == 4 ? 360 : 371);
        float b = -u/.9f;
        x = column ? 1016+a : 1000 + .91531148f*a - .40274669f*b;
        y = column ? 240+b : 400 + .40274669f*a + .91531148f*b;
    } else {
        x = (z == 3 ? 600 + (606-538)/.9f : 676) + (speed ? -u : u) * (p.orientation & 2 ? -1 : 1);
        y = (z == 3 ? 400 + (285-416)/.9f : 254) + v;
    }
    float edge = smaller(442-y, y-54);
    if (column) {
        float t = smaller(1, (400-y)/320.f);
        float shift = style == 4 ? 44*t : 0;
        float right = style == 2 ? 675+52*t : 710+shift;
        edge = smaller(edge, smaller(x-568-shift, right-x));
    } else {
        float dx = 1000-x, dy = 400-y;
        float r = __builtin_sqrtf(dx*dx + dy*dy);
        edge = smaller(edge, smaller(r-310, 450-r));
        edge = smaller(edge, dx*0.7373f-dy*0.6756f+36);
    }
    if (edge <= 0) return 0;
    if (edge >= 20) return alpha;
    return (int)(alpha*edge*edge/400 + 0.5f);
}

static int gauge_alpha(int style, float x, float y, int alpha) {
    if (contour) return contour_pixel(gauge_area.x + (int)x, gauge_area.y + (int)y) ? alpha : 0;
    x = gauge_area.x + SCALE*x + SCALE/2;
    y = gauge_area.y + SCALE*y + SCALE/2;
    // Include a texel of padding for bilinear filtering on the PRND boundary.
    if (z == 3 && x >= CITYRAY_PRND_X-SCALE && x < CITYRAY_PRND_X+CITYRAY_PRND_W+SCALE &&
            y >= CITYRAY_PRND_Y-SCALE) return 0;
    int rpm = gauge_coverage(style, x, y, alpha, 0);
    int speed = gauge_coverage(style, x, y, alpha, 1);
    return rpm > speed ? rpm : speed;
}

static int post_plane(Plane *plane, Bounds area, int mask_alpha, int style, double seconds) {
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
            for (int x = 0; x < area.w; ++x) row[x*4+3] = style < 0
                    ? mask_alpha : gauge_alpha(style, x, y, mask_alpha);
        }
    } else if (plane == &base) render_background(pixels, stride);
    else render_effects(pixels, stride, seconds);
    if (!plane->visible && screen_set_window_property_iv(window, VISIBLE, &(int){1})) return 0;
    plane->visible = 1;
    return !screen_post_window(window, buffers[0], 1, rect, 0);
}

static int post_frame(Plane *plane, double seconds) {
    return post_plane(plane, box, -1, -1, seconds);
}

/* Wire IDs match SceneConfig. No OVERLAY usage or explicit hardware pipeline.
 * SOURCE is confined to the middle half, with the control visible around it. */
static int open_masks(int mode, const GaugePlacement *places, int layers, const uint8_t *bits) {
    enum { SINGLE = 1, FOUR, TUNED, STRAIGHT, PREMULTIPLIED, SOURCE_CENTER, EIGHT, SIXTEEN };
    static const int tuned[] = {255, 120, 96, 78, 66, 57, 51, 46, 42, 38, 35, 32, 30, 28, 27, 25, 24};
    if (mode >= LOCAL_FIRST && mode <= LOCAL_LAST) {
        if (display != 2 || (z != 0 && z != 3) || box.w != MAX_W || box.h != MAX_H) return 0;
        if (layers <= -MASK_PLANES || layers >= MASK_PLANES || (!layers && bits)) return 0;
        int first = z + 1;
        if (layers < 0) {
            if (z != 3) return 0;
            first = z + layers; // Cityray: last mask immediately below the stock window.
            layers = -layers;
        }
        contour = bits;
        gauge_area = z == 3 ? box : (Bounds){548, 48, 824, 400};
        for (int i = 0; i < 2; ++i) {
            GaugePlacement p = places[i];
            if ((p.orientation & ~3) || p.percent < 50 || p.percent > 150 || p.x < 0 || p.x > MAX_W ||
                    p.y < 0 || p.y > MAX_H) return 0;
            placements[i] = p;
            if (p.x != 676 || p.y != 254 || p.percent != 100 || p.orientation) gauge_area = box;
        }
        // No opaque backing. The stock wallpaper remains outside the two gauge contours.
        if (contour && !contour_bounds()) return 1;
        int divisor = contour ? 1 : SCALE;
        Bounds buffer = {0, 0, gauge_area.w/divisor, gauge_area.h/divisor};
        for (int i = 1; i <= layers; ++i) {
            if (!create_plane(&masks[i], gauge_area, first+i-1, 3, -1, contour ? 0 : SCALE) ||
                    !post_plane(&masks[i], buffer, tuned[i], mode-LOCAL_FIRST, 0)) return 0;
        }
        return 1;
    }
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
        if (!post_plane(&masks[i], area, alpha, -1, 0)) return 0;
    }
    return 1;
}
