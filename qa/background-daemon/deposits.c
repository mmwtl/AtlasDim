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
        for (int t = 0; t <= 300; t += 75) {
            memset(frame, 0, sizeof frame);
            deposits(frame[0], sizeof frame[0], 17+t);
            int count = 0;
            unsigned quarters = 0;
            for (int x = 0; x < MAX_W; ++x) {
                float bottom = edge ? MAX_H : rim(mask == 2 ? x+.5f : x);
                for (int y = 0; y < MAX_H; ++y) {
                    if ((mask == 4 || mask == 8) && t > 0)
                        assert(frame[y][4*x+3] >= full[y][4*x+3]);
                    if (!frame[y][4*x+3]) continue;
                    if (mask == 2 || mask == 4 || mask == 8) assert(y < rim(x+.5f));
                    quarters |= 1u << (x/(MAX_W/4));
                    assert(y >= bottom-(mask == 2 ? 4 : 13) && y <= bottom+1);
                    ++count;
                }
            }
            assert(t == 0 ? count == 0 : count > previous);
            if ((mask == 4 || mask == 8 || mask == 2) && t == 75) assert(quarters == 15);
            if (mask == 4 || mask == 8) memcpy(full, frame, sizeof full);
            previous = count;
        }
        if (edge) {
            int touches = 0;
            for (int x = 0; x < MAX_W; ++x) touches |= frame[MAX_H-1][4*x+3];
            assert(touches);
        }
        memcpy(full, frame, sizeof full);
        memset(frame, 0, sizeof frame);
        deposits(frame[0], sizeof frame[0], 3617);
        assert(!memcmp(full, frame, sizeof full));
    }
}

int main(void) {
    check_deposits(0);
    check_deposits(SCREEN_BOTTOM);
    puts("PASS native deposits: 31 combinations per model, Atlas contour, Cityray bottom, growth and cap");
    return 0;
}
