/* Compile background.c with ATLAS_HOST_TEST. Only Screen calls are replaced. */
#include <assert.h>
#include <stdio.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
static int width, height, index_, opened, shown;
static char displays[2];
static uint8_t buffers[2][532][1920*4+32];
int screen_create_context(void **out, int flags) {
    assert(!flags && !opened);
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
    *out = &opened;
    opened = 1;
    return 0;
}
int screen_set_window_property_iv(void *w, int key, const int *value) {
    assert(w && opened);
    if (key == 40) { width = value[0]; height = value[1]; }
    if (key == 51) shown = *value;
    if (key == 54) assert(*value == 0);
    return 0;
}
int screen_set_window_property_pv(void *w, int key, void **d) {
    assert(w && key == 11 && *d == displays+1);
    return 0;
}
int screen_create_window_buffers(void *w, int count) {
    assert(w && count == 2);
    return 0;
}
int screen_get_window_property_iv(void *w, int key, int *out) {
    assert(w && key == 5);
    out[0] = width; out[1] = height;
    return 0;
}
int screen_get_window_property_pv(void *w, int key, void **out) {
    if (key == 11) { *out = displays+1; return 0; }
    assert(w && key == 37);
    out[0] = buffers[index_];
    return 0;
}
int screen_get_buffer_property_iv(void *b, int key, int *out) {
    assert(b && key == 44);
    *out = sizeof buffers[0][0];
    return 0;
}
int screen_get_buffer_property_pv(void *b, int key, void **out) {
    assert(b && key == 34);
    *out = b;
    return 0;
}
int screen_post_window(void *w, void *b, int n, const int *rect, int flags) {
    assert(w && shown && b == buffers[index_] && n == 1 && rect[2] == width &&
           rect[3] == height && !flags);
    unsigned hash = 0;
    for (int y = 0; y < height; ++y)
        for (int x = 0; x < width*4; ++x) hash = hash*31 + buffers[index_][y][x];
    uint8_t *p = buffers[index_][height/2];
    printf("POST %u %u %u %u %u %u\n", hash, p[0], p[width*2], p[width*2+1],
           p[width*2+2], p[width*2+3]);
    fflush(stdout);
    index_ ^= 1;
    return 0;
}
int screen_destroy_window(void *w) {
    assert(w && opened);
    opened = shown = 0;
    puts("CLOSE");
    fflush(stdout);
    return 0;
}
int screen_destroy_context(void *ctx) { assert(ctx && !opened); return 0; }
