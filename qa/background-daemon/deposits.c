/* Exercise the native renderer at fixed times without sleeping or changing the daemon clock. */
#define main daemon_main
#include "../../qnx/src/background.c"
#undef main
#include <assert.h>

static uint8_t frame[MAX_H][MAX_W*4], full[MAX_H][MAX_W*4];

static void check_deposits(unsigned edge) {
    box = (Bounds){0, 0, MAX_W, MAX_H};
    for (int i = 0; i < DEPOSIT_COUNT; ++i) deposit_start[i] = 17;
    for (unsigned mask = 1; mask < SCREEN_BOTTOM; ++mask) {
        fx.deposits = edge | mask;
        deposit_count = 0;
        int previous = 0;
        for (int t = 0; t <= 600; t += 150) {
            memset(frame, 0, sizeof frame);
            deposits(frame[0], sizeof frame[0], 17+t);
            int count = 0;
            unsigned quarters = 0, sections = 0;
            for (int x = 0; x < MAX_W; ++x) {
                float bottom = edge ? MAX_H : rim(mask == 2 ? x+.5f : x);
                for (int y = 0; y < MAX_H; ++y) {
                    if ((mask == 4 || mask == 8) && t > 0)
                        assert(frame[y][4*x+3] >= full[y][4*x+3]);
                    if (!frame[y][4*x+3]) continue;
                    if (mask == 2 || mask == 4 || mask == 8) assert(y < rim(x+.5f));
                    sections |= 1u << (x/80);
                    quarters |= 1u << (x/(MAX_W/4));
                    assert(y >= bottom-(mask == 2 ? 4 : 13) && y <= bottom+1);
                    ++count;
                }
            }
            assert(t == 0 ? count == 0 : count > previous);
            if ((mask == 4 || mask == 8 || mask == 2) && t == 150) assert(quarters == 15);
            if (mask == 4 || mask == 8) memcpy(full, frame, sizeof full);
            if (edge && mask == 16 && t == 600) assert(sections == 0xffffff);
            previous = count;
        }
        if (edge) {
            int covered = 0;
            for (int x = 0; x < MAX_W; ++x) covered += frame[MAX_H-1][4*x+3] != 0;
            assert(covered > 0);
            if (mask & 1) assert(covered == MAX_W);
        }
        memcpy(full, frame, sizeof full);
        memset(frame, 0, sizeof frame);
        deposits(frame[0], sizeof frame[0], 3617);
        assert(!memcmp(full, frame, sizeof full));
    }
}

static void check_cityray_prnd_cutout(void) {
    init_particles();
    init_glow();
    init_fog();
    fx = (Effects){
        .density = 100, .size = 300, .speed = 100, .alpha = 255,
        .lights = 100, .light_size = 300, .light_speed = 100,
        .fog = 100, .fog_speed = 100, .cyber_color = 0, .cyber_length = 100
    };
    for (int i = 0; i < KIND_COUNT; ++i)
        fx.particles[i] = (Particles){100, 300, 100};
    for (int i = 0; i < DEPOSIT_COUNT; ++i) deposit_start[i] = 0;

    /* Atlas mode draws normally across the bottom-right corner. */
    box = (Bounds){0, 0, MAX_W, MAX_H};
    fx.deposits = DEPOSIT_MASK;
    deposit_count = 0;
    render_effects(frame[0], sizeof frame[0], 600.0);
    int atlas_prnd = 0;
    for (int y = CITYRAY_PRND_Y; y < CITYRAY_PRND_Y + CITYRAY_PRND_H; ++y)
        for (int x = CITYRAY_PRND_X; x < CITYRAY_PRND_X + CITYRAY_PRND_W; ++x)
            atlas_prnd += frame[y][4*x+3] != 0;
    assert(atlas_prnd > 0);

    /* Cityray mode clears the PRND zone both with deposits and with fog/lights only. */
    unsigned modes[] = {SCREEN_BOTTOM | DEPOSIT_MASK, SCREEN_BOTTOM};
    for (unsigned m = 0; m < 2; ++m) {
        fx.deposits = modes[m];
        deposit_count = 0;
        render_effects(frame[0], sizeof frame[0], 600.0);
        int outside = 0;
        for (int y = 0; y < MAX_H; ++y) {
            for (int x = 0; x < MAX_W; ++x) {
                int in_prnd = x >= CITYRAY_PRND_X && x < CITYRAY_PRND_X + CITYRAY_PRND_W
                           && y >= CITYRAY_PRND_Y && y < CITYRAY_PRND_Y + CITYRAY_PRND_H;
                if (in_prnd) {
                    for (int c = 0; c < 4; ++c) assert(frame[y][4*x+c] == 0);
                } else if (frame[y][4*x+3]) {
                    ++outside;
                }
            }
        }
        assert(outside > 0);
    }

    /* Cropped window intersecting PRND keeps the exact cluster-space cutout. */
    box = (Bounds){1800, 400, 120, 132};
    fx.deposits = SCREEN_BOTTOM | 1;
    deposit_count = 0;
    static uint8_t crop[132][120*4];
    render_effects(crop[0], sizeof crop[0], 600.0);
    int crop_outside = 0;
    for (int y = 0; y < box.h; ++y) {
        for (int x = 0; x < box.w; ++x) {
            int cx = box.x + x, cy = box.y + y;
            int in_prnd = cx >= CITYRAY_PRND_X && cx < CITYRAY_PRND_X + CITYRAY_PRND_W
                       && cy >= CITYRAY_PRND_Y && cy < CITYRAY_PRND_Y + CITYRAY_PRND_H;
            uint8_t *p = crop[y] + x * 4;
            if (in_prnd) {
                for (int c = 0; c < 4; ++c) assert(p[c] == 0);
            } else if (p[3]) {
                ++crop_outside;
            }
        }
    }
    assert(crop_outside > 0);
}

int main(void) {
    uint64_t frame_time = 100;
    for (int i = 0; i < 60; ++i) frame_time = next_frame(100, frame_time + 3);
    assert(frame_time == 1100 && next_frame(100, 1200) == 1217);
    check_deposits(0);
    check_deposits(SCREEN_BOTTOM);
    check_cityray_prnd_cutout();
    puts("PASS native deposits & Cityray PRND cutout");
    return 0;
}
