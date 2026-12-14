/* Exercise the native renderer at fixed times without sleeping or changing the daemon clock. */
#define main daemon_main
#include "../../qnx/src/background.c"
#undef main
#include <assert.h>

static uint8_t frame[MAX_H][MAX_W*4], full[MAX_H][MAX_W*4];

int main(void) {
    box = (Bounds){0, 0, MAX_W, MAX_H};
    for (int i = 0; i < DEPOSIT_COUNT; ++i) deposit_start[i] = 17;
    for (fx.deposits = 1; fx.deposits < (1u << DEPOSIT_COUNT); ++fx.deposits) {
        int previous = 0;
        for (int t = 0; t <= 300; t += 75) {
            memset(frame, 0, sizeof frame);
            deposits(frame[0], sizeof frame[0], 17+t);
            int count = 0;
            for (int x = 0; x < MAX_W; ++x) {
                float bottom = rim(x);
                for (int y = 0; y < MAX_H; ++y) {
                    if (!frame[y][4*x+3]) continue;
                    assert(y >= bottom-(fx.deposits == 2 ? 4 : 13) && y <= bottom+1);
                    ++count;
                }
            }
            assert(t == 0 ? count == 0 : count > previous);
            previous = count;
        }
        memcpy(full, frame, sizeof full);
        memset(frame, 0, sizeof frame);
        deposits(frame[0], sizeof frame[0], 3617);
        assert(!memcmp(full, frame, sizeof full));
    }
    puts("PASS native deposits: 31 combinations, contour, five-minute growth and cap");
    return 0;
}
