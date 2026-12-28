/* Compile background.c with ATLAS_HOST_TEST. Only Screen calls are replaced. */
#include <assert.h>
#include <stdio.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
typedef struct {
    int count, width, height, buffer_w, buffer_h, index, shown, x, y, z, transparency, alpha_mode;
    uint8_t buffers[2][532][1920*4+32];
} Window;
static Window windows[38];
static int opened, overlay_only, direct, local, exact;
static char displays[2];
int screen_create_context(void **out, int flags) {
    assert(!flags && !opened);
    exact = 0;
    overlay_only = getenv("TEST_OVERLAY") != NULL;
    local = getenv("TEST_LOCAL") != NULL;
    direct = getenv("TEST_DIRECT") != NULL;
    *out = displays;
    return 0;
}
int screen_get_context_property_iv(void *c, int key, int *out) {
    assert(c && key == 59);
    *out = 2;
    return 0;
}
int screen_get_context_property_pv(void *c, int key, void **out) {
    assert(c && key == 60);
    out[0] = displays;
    out[1] = displays+1;
    return 0;
}
int screen_get_display_property_iv(void *d, int key, int *out) {
    assert(key == 87);
    *out = d == displays ? 1 : 2;
    return 0;
}
int screen_create_window(void **out, void *ctx) {
    assert(ctx);
    assert(opened < (local ? 38 : direct ? 37 : overlay_only ? 1 : 2));
    windows[opened].buffer_w = windows[opened].buffer_h = 0;
    windows[opened].alpha_mode = -1;
    *out = &windows[opened++];
    return 0;
}
int screen_set_window_property_iv(void *w, int key, const int *value) {
    assert(w && opened);
    Window *win = w;
    if (key == 5) { win->buffer_w = value[0]; win->buffer_h = value[1]; }
    if (key == 40) { win->width = value[0]; win->height = value[1]; }
    if (key == 51) win->shown = *value;
    if (key == 1) win->alpha_mode = *value;
    if (key == 35) { win->x = value[0]; win->y = value[1]; }
    if (key == 46) win->transparency = *value;
    if (key == 54) win->z = *value;
    if (!direct && !local && key == 54) assert(*value == (overlay_only ? 4 : win == windows ? 1 : 0));
    return 0;
}
int screen_set_window_property_pv(void *w, int key, void **d) {
    assert(w && key == 11 && *d == displays+1);
    return 0;
}
int screen_create_window_buffers(void *w, int count) {
    assert(w && (local ? (count == 1 || count == 2) : count == (direct ? 1 : 2)));
    Window *win = w;
    win->count = count;
    if (!win->buffer_w) {
        win->buffer_w = win->width;
        win->buffer_h = win->height;
    }
    return 0;
}
int screen_get_window_property_iv(void *w, int key, int *out) {
    if (key == 1) { *out = ((Window *)w)->alpha_mode; return 0; }
    if (key == 46) { *out = ((Window *)w)->transparency; return 0; }
    assert(w && (key == 5 || key == 40));
    Window *win = w;
    out[0] = key == 5 ? win->buffer_w : win->width;
    out[1] = key == 5 ? win->buffer_h : win->height;
    return 0;
}
int screen_get_window_property_pv(void *w, int key, void **out) {
    if (key == 11) { *out = displays+1; return 0; }
    assert(w && key == 37);
    Window *win = w;
    out[0] = win->buffers[win->index];
    return 0;
}
int screen_get_buffer_property_iv(void *b, int key, int *out) {
    assert(b && key == 44);
    *out = sizeof windows[0].buffers[0][0];
    return 0;
}
int screen_get_buffer_property_pv(void *b, int key, void **out) {
    assert(b && key == 34);
    *out = b;
    return 0;
}
int screen_post_window(void *w, void *b, int n, const int *rect, int flags) {
    Window *win = w;
    int width = win->buffer_w, height = win->buffer_h;
    uint8_t (*pixels)[1920*4+32] = win->buffers[win->index];
    assert(opened && win->shown && b == pixels && n == 1 && !rect[0] && !rect[1] && rect[2] == width &&
           rect[3] == height && !flags);
    if (local && win->count == 2 && win->z != 0) assert(win->z == (overlay_only ? 3 : 0) + opened);
    if (local && overlay_only && win->count == 2 && (opened == 1 || exact)) {
        printf("LAYERS %d %d\n", opened-1, windows[0].z);
        fflush(stdout);
        return 0;
    }
    if (local && overlay_only && win->count == 2 && opened > 1)
        assert(windows[0].z == 4);
    if (local && win->count == 1) {
        if (overlay_only && width == 16) {
            assert(height == 8 && win->x == 400 && win->y == 200 && win->z == windows[0].z + opened - 1);
            for (int y = 0; y < 8; ++y) for (int x = 0; x < 16; ++x)
                assert(!!pixels[y][4*x+3] == ((!x && !y) || (x == 15 && y == 7)));
            exact = 1;
            return 0;
        }
        if (overlay_only) {
            assert(win->z == windows[0].z + opened - 1 && win->transparency == 3 && width == 480 && height == 133);
            assert(pixels[70][145*4+3] && pixels[121][444*4+3]);
            for (int y = 110; y < 133; ++y)
                for (int x = 453; x <= 472; ++x) assert(!pixels[y][4*x+3]);
            return 0;
        }
        assert(win->z == opened && win->transparency == 3);
        if (width == 480) {
            assert(height == 133 && win->width == 1920 && win->height == 532);
            if (pixels[30][250*4+3]) {
                assert(pixels[30][230*4+3] && pixels[30][270*4+3]);
                assert(pixels[75][130*4+3] && !pixels[75][350*4+3]);
                return 0;
            }
            if (pixels[95][174*4+3]) {
                assert(pixels[11][348*4+3] && pixels[95][150*4+3] && pixels[11][373*4+3]);
                assert(!pixels[60][174*4+3] && !pixels[55][348*4+3]);
                return 0;
            }
            assert(pixels[77][94*4+3] && pixels[121][332*4+3]);
            assert(!pixels[85][151*4+3] && !pixels[85][240*4+3]);
            return 0;
        }
        assert(win->x == 548 && win->y == 48);
        assert(width == 206 && height == 100 && win->width == 824 && win->height == 400);
        int peak = 0;
        for (int y = 0; y < height; ++y) for (int x = 0; x < width; ++x) {
            uint8_t *p = pixels[y] + 4*x;
            assert(!p[0] && !p[1] && !p[2] && p[3] == pixels[y][4*(width-1-x)+3]);
            if (x == 0 || !y || y == height-1 || (x >= 70 && x < 136)) assert(!p[3]);
            if (p[3] > peak) peak = p[3];
        }
        assert(peak > 0 && peak <= 120 && pixels[85][4*14+3] == peak);
        return 0;
    }

    if (direct) {
        int alpha = pixels[0][3];
        for (int y = 0; y < height; ++y) for (int x = 0; x < width; ++x) {
            uint8_t *p = pixels[y] + 4*x;
            assert(!p[0] && !p[1] && !p[2] && p[3] == alpha);
        }
        printf("MASK %d %d %d %d %d %d %d %d %d %d\n", win->z, win->x, win->y, win->width, win->height,
                width, height, win->transparency, win->alpha_mode, alpha);
        fflush(stdout);
        return 0;
    }
    unsigned hash = 0;
    for (int y = 0; y < height; ++y)
        for (int x = 0; x < width*4; ++x) hash = hash*31 + pixels[y][x];
    if (overlay_only && width == 1920 && height == 532) {
        for (int y = 440; y < 532; ++y)
            for (int x = 1815; x < 1890; ++x)
                for (int c = 0; c < 4; ++c) assert(pixels[y][4*x+c] == 0);
    }
    unsigned white = 0;
    for (int y = 0; y < height; ++y) {
        for (int x = 0; x < width/5; ++x) {
            uint8_t *p = pixels[y] + 4*x;
            if (p[3] > 80 && p[0] == p[3] && p[1] == p[3] && p[2] == p[3]) ++white;
        }
    }
    uint8_t *p = pixels[height/2];
    printf("%s %u %u %u %u %u %u", win != windows ? "BASE" : "POST", hash,
           p[0], p[width*2], p[width*2+1], p[width*2+2], p[width*2+3]);
    if (win == windows) printf(" %u", white);
    putchar('\n');
    fflush(stdout);
    win->index ^= 1;
    return 0;
}
int screen_destroy_window(void *w) {
    assert(opened && w == &windows[opened-1]);
    windows[--opened].shown = 0;
    if (opened && !direct && !local) puts("DROP BASE");
    return 0;
}
int screen_destroy_context(void *ctx) {
    assert(ctx && !opened);
    puts("CLOSE");
    fflush(stdout);
    return 0;
}
