/* AtlasDim background server. Little-endian gcp/1 envelope, Atlas-specific payloads.
 * The only platform-dependent graphics code is in background_screen.h. */
#ifdef ATLAS_QNX_CROSS
#include "qnx_libc.h"
int socket(int, int, int);
int bind(int, const void *, unsigned);
int listen(int, int);
int accept(int, void *, unsigned *);
int setsockopt(int, int, int, const void *, unsigned);
int close(int);
void _exit(int);
void (*signal(int, void (*)(int)))(int);
#define SIGPIPE 13
#define SIG_IGN ((void (*)(int))1)
#define SOL_SOCKET 65535
#define SO_REUSEADDR 4
#define AF_INET 2
#define SOCK_STREAM 1
struct sockaddr_in {
    uint8_t sin_len, sin_family;
    uint16_t sin_port;
    struct { uint32_t s_addr; } sin_addr;
    uint8_t zero[8];
};
#define htons(x) __builtin_bswap16(x)
#else
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <time.h>
#include <signal.h>
#include <unistd.h>
#include <poll.h>
#include <netinet/in.h>
#include <sys/socket.h>
#endif

enum { MAX_W = 1920, MAX_H = 532, PORT = 50211, FPS = 60, TIMEOUT_MS = 3500 };
enum { MAGIC = 0x31504347, OPEN = 0x40, BASE = 0x41, EFFECTS = 0x42,
       READY = 0x43, DIRECT = 0x44, GAUGES = 0x45, GAUGE_DELTA = 0x46,
       ACK = 0x11, PING = 3, PONG = 4, BYE = 5 };
typedef struct {
    uint32_t magic;
    uint16_t type, flags;
    uint32_t seq, length, crc, header_crc;
} Header;
typedef struct { int32_t x, y, w, h; } Bounds;
enum Kind { RAIN, LEAVES, STARS, SPARKS, SAKURA, LIGHTNING, CYBER, KIND_COUNT };
typedef struct { uint32_t density, size, speed; } Particles;
typedef struct {
    uint32_t density, size, speed, shade, width, sides, alpha;
    uint32_t lights, light_size, light_speed, fog, fog_speed;
    Particles particles[KIND_COUNT];
    uint32_t deposits, cyber_color, cyber_length;
} Effects;
_Static_assert(sizeof(Header) == 24 && sizeof(Bounds) == 16 && sizeof(Effects) == 144, "wire ABI");

static Bounds box;
static Effects fx;
/* Keep the original RGBA for edits. Screen retains the posted static background. */
static uint32_t source[MAX_W * MAX_H];
static int display, z;
static uint32_t peer;
static uint64_t now_ms(void) {
    struct timespec t;
    if (clock_gettime(CLOCK_MONOTONIC, &t)) _exit(1);
    return (uint64_t)t.tv_sec * 1000 + t.tv_nsec / 1000000;
}

#include "background_screen.h"

static float clamp(float x) { return x < 0 ? 0 : x > 1 ? 1 : x; }

static float brightness(float x, float y) {
    if (!fx.width || !fx.shade || !fx.sides) return 1;
    float scale = (float)fx.shade / fx.width;
    float start = 1 - fx.width * 0.01f;
    if (fx.sides == 15)
        return 1 - clamp((__builtin_sqrtf(x*x + y*y) - start) * scale);
    float v = 1;
    if (fx.sides & 1) v *= 1 - clamp((-x - start) * scale);
    if (fx.sides & 2) v *= 1 - clamp(( x - start) * scale);
    if (fx.sides & 4) v *= 1 - clamp((-y - start) * scale);
    if (fx.sides & 8) v *= 1 - clamp(( y - start) * scale);
    return v;
}

static void render_background(uint8_t *buffer, int stride) {
    for (int y = 0; y < box.h; ++y) {
        for (int x = 0; x < box.w; ++x) {
            int i = y * box.w + x;
            float b = brightness((2*x+1)/(float)box.w - 1, (2*y+1)/(float)box.h - 1);
            uint32_t p = source[i];
            unsigned l = (uint8_t)(fx.alpha * b + 0.5f);
            unsigned a = fx.alpha - l + ((p >> 24) * l + 127) / 255;
            unsigned r = ((p & 255) * l + 127) / 255;
            unsigned g = (((p >> 8) & 255) * l + 127) / 255;
            unsigned blue = (((p >> 16) & 255) * l + 127) / 255;
            uint8_t *pout = buffer + y*stride + x*4;
            pout[0] = blue;
            pout[1] = g;
            pout[2] = r;
            pout[3] = a;
        }
    }
}

/* Same 48-bit LCG as java.util.Random in SceneRenderer. */
static unsigned bits(uint64_t *state, int count) {
    *state = (*state * 0x5deece66dULL + 11) & 0xffffffffffffULL;
    return (unsigned)(*state >> (48 - count));
}
static double fraction(uint64_t *state) {
    uint64_t high = bits(state, 26);
    return ((high << 27) + bits(state, 27)) / 9007199254740992.0;
}
static double wrap(double x, double n) { return x - (uint64_t)(x / n) * n; }

/* Short periodic sine approximation, subpixel error at 13 px amplitude. */
static float wave(double phase) {
    float x = (float)(wrap(phase + 3.141592654, 6.283185307) - 3.141592654);
    float y = 1.27323954f*x - 0.405284735f*x*__builtin_fabsf(x);
    return y + 0.225f*(y*__builtin_fabsf(y)-y);
}

/* Same four radial stops as the Android preview. Interpolate BGRA in a lookup table. */
static uint8_t glow[256][4];
static void init_glow(void) {
    const unsigned stops[] = {0, 31, 89, 255};
    const int colors[][4] = {{194,250,255,255}, {164,247,255,230}, {92,232,213,76}, {99,210,179,0}};
    for (int i = 0; i < 3; ++i) {
        for (unsigned r = stops[i]; r <= stops[i+1]; ++r) {
            float t = (float)(r - stops[i]) / (stops[i+1] - stops[i]);
            for (int c = 0; c < 4; ++c)
                glow[r][c] = colors[i][c] + t*(colors[i+1][c] - colors[i][c]);
        }
    }
}

static void fireflies(uint8_t *buffer, int stride, double seconds) {
    double t = seconds * fx.light_speed / 100.0;
    for (unsigned i = 0; i < fx.lights; ++i) {
        float phase = 0.5f + 0.5f*wave(seconds*(0.72 + i%5*0.09) + i*2.17);
        float pulse = 0.04f + 0.96f*phase*phase*phase;
        float cx = box.w*(0.08 + (i*317+99)%840/1000.0) + 28*wave(t*(0.19+i%3*0.04) + i*3.2);
        float cy = box.h*(0.27 + (i*173+65)%560/1000.0) + 16*wave(t*0.31+i) + 5*wave(t*0.63+i*1.7);
        float radius = (14 + i*7%11) * fx.light_size / 100.f;
        for (int y = (int)(cy-radius); y <= cy+radius; ++y) {
            if (y < 0 || y >= box.h) continue;
            uint8_t *row = buffer + y*stride;
            for (int x = (int)(cx-radius); x <= cx+radius; ++x) {
                if (x < 0 || x >= box.w) continue;
                float dx = x+0.5f-cx, dy = y+0.5f-cy;
                unsigned r = __builtin_sqrtf(dx*dx + dy*dy) * (255.f/radius);
                if (r >= 255) continue;
                unsigned a = glow[r][3] * pulse;
                if (!a) continue;
                uint8_t *p = row + x*4;
                for (int c = 0; c < 4; ++c) {
                    unsigned target = c == 3 ? 255 : glow[r][c];
                    p[c] = (p[c]*(255-a) + target*a + 127)/255;
                }
            }
        }
    }
}

/* Seamless alpha tile shared by three drifting bands. See SceneRenderer.Fog. */
static uint8_t mist[96][512];
static void init_fog(void) {
    uint64_t seed = 532 ^ 0x5deece66dULL;
    for (int i = 0; i < 180; ++i) {
        int cx = bits(&seed, 9);
        int cy = 32 + bits(&seed, 5);
        int rx = 16 + bits(&seed, 6);
        int ry = 8 + bits(&seed, 5)*3/4;
        int amount = 8 + bits(&seed, 5);
        for (int y = -ry; y <= ry; ++y) {
            for (int x = -rx; x <= rx; ++x) {
                float d = 1 - (float)(x*x)/(rx*rx) - (float)(y*y)/(ry*ry);
                if (d <= 0) continue;
                uint8_t *a = &mist[cy+y][(cx+x)&511];
                int value = *a + (int)(amount*d*d);
                *a = value > 255 ? 255 : value;
            }
        }
    }
}

/* Blend two independent 16-bit lanes. (x + 1 + (x >> 8)) >> 8 is
 * exact division by 255 for the rounded channel sums below. */
static unsigned blend_pair(unsigned dst, unsigned src, unsigned a) {
    unsigned v = (dst & 0xff00ff)*(255-a) + (src & 0xff00ff)*a + 0x7f007f;
    return ((v + 0x10001 + ((v >> 8) & 0xff00ff)) >> 8) & 0xff00ff;
}

static void blend(uint8_t *p, unsigned rgb, unsigned a) {
    unsigned dst;
    __builtin_memcpy(&dst, p, 4);
    unsigned out = blend_pair(dst, rgb, a)
                 | (blend_pair(dst >> 8, (rgb >> 8) | 0xff0000, a) << 8);
    __builtin_memcpy(p, &out, 4);
}

static void fog(uint8_t *buffer, int stride, double seconds) {
    double t = seconds * fx.fog_speed / 100;
    /* All three layers repeat the same texture rows. Reuse the composite only
     * when no earlier effect can vary underneath it. */
    int clear_under_fog = !fx.particles[STARS].density && !fx.particles[LIGHTNING].density &&
                !fx.particles[CYBER].density;
    int previous = -1;
    unsigned step = (512u << 16) / box.w;
    for (int y = 0; y < box.h; ++y) {
        int line = (2*y+1)*96/box.h;
        if (line < 24) continue;
        if (clear_under_fog && line == previous) {
            memcpy(buffer + y*stride, buffer + (y-1)*stride, box.w*4);
            continue;
        }
        previous = line;
        for (int i = 0; i < 3; ++i) {
            int v = line - 24 - i*34;
            if (v < 0 || v >= 96) continue;
            double shift = i*173 + t*(i == 1 ? -3 : 2+i*2);
            unsigned offset = (unsigned)(int64_t)(shift*256);
            unsigned strength = fx.fog * (100 - i*15) / 50;
            uint8_t *row = buffer + y*stride;
            unsigned u = step/2 - (offset << 8) - 32768;
            for (int x = 0; x < box.w; ++x, u += step) {
                unsigned k = (u >> 16) & 511, f = (u >> 8) & 255;
                unsigned a = ((256-f)*mist[v][k] + f*mist[v][(k+1)&511]) * strength >> 16;
                if (!a) continue;
                blend(row + x*4, 0xb5c9da, a);
            }
        }
    }
}

/* Keep the original blend order, including overlaps with moving particles. */
typedef struct { unsigned offset, rgba; } DepositPixel;
enum { CACHE_LIMIT = 65536 }; /* 512 KiB. A full cache is never replayed. */
static DepositPixel deposit_cache[CACHE_LIMIT];
static unsigned deposit_count;
static int record_deposits;

static void pixel(uint8_t *buffer, int stride, int x, int y, unsigned rgb, unsigned a) {
    if (!a || x < 0 || y < 0 || x >= box.w || y >= box.h) return;
    unsigned offset = y*stride + x*4;
    if (record_deposits && deposit_count < CACHE_LIMIT)
        deposit_cache[deposit_count++] = (DepositPixel){offset, rgb | (a << 24)};
    blend(buffer + offset, rgb, a);
}

/* Walk the longer axis, covering only the width of the streak. */
static void streak(uint8_t *buffer, int stride, float x, float y, float dx, float dy,
                   float width, unsigned rgb, unsigned alpha) {
    int vertical = __builtin_fabsf(dy) > __builtin_fabsf(dx);
    float start = vertical ? y : x, end = start + (vertical ? dy : dx);
    float lo = start < end ? start : end, hi = start < end ? end : start;
    for (int i = (int)lo; i < hi; ++i) {
        float f = (i+.5f-start)/(end-start);
        float mid = vertical ? x + dx*f : y + dy*f;
        float coverage = clamp(i+1-lo) * clamp(hi-i);
        for (int j = (int)(mid-width*.5f-1); j <= mid+width*.5f+1; ++j) {
            float a = coverage * clamp(width*.5f+.5f-__builtin_fabsf(j+.5f-mid));
            pixel(buffer, stride, vertical ? j : i, vertical ? i : j, rgb, alpha*a);
        }
    }
}

static const unsigned leaf_colors[] = {0xe56930, 0xffbf46, 0xc6442a, 0xd69235};

static const unsigned pink[] = {0xffccda, 0xff89af, 0xffeee9, 0xf46d9d};
static const unsigned neon[] = {0x40f7df, 0xff58c9, 0x55fa80};

/* Three bits per row, top to bottom. Same pixel font in the preview. */
static void glyph(uint8_t *buffer, int stride, int x, int y, int unit, unsigned code,
                  unsigned color, unsigned alpha) {
    static const unsigned font[] = {075557, 026227, 075557, 026227, 025752, 002720, 075557, 052525};
    if (!alpha) return;
    unsigned bits = font[code % 8];
    unsigned ink = 0;
    blend((uint8_t *)&ink, color, alpha);
    for (int row = 0; row < 5; ++row) {
        for (int col = 0; col < 3; ++col) {
            if (!(bits & (1u << (14-row*3-col)))) continue;
            int left = x+col*unit, top = y+row*unit;
            if (unit == 1) {
                pixel(buffer, stride, left, top, color, alpha);
                continue;
            }
            /* Larger glyphs belong to moving code. Most land on clear pixels. */
            for (int v = top < 0 ? 0 : top; v < top+unit && v < box.h; ++v) {
                for (int u = left < 0 ? 0 : left; u < left+unit && u < box.w; ++u) {
                    uint8_t *p = buffer + v*stride + u*4;
                    if (p[3]) blend(p, color, alpha);
                    else __builtin_memcpy(p, &ink, 4);
                }
            }
        }
    }
}

static void cyber(uint8_t *buffer, int stride, double seconds) {
    Particles p = fx.particles[CYBER];
    double t = seconds*p.speed/100;
    unsigned color = neon[fx.cyber_color];
    for (unsigned i = 0; i < p.density; ++i) {
        int x = (int)((i*37%100+.5)*box.w/100);
        int unit = 1+(2+i%3)*p.size/100;
        int n = (8+i%8)*fx.cyber_length/100;
        int period = box.h+6*unit*n;
        int head = (int)wrap(i*137+t*(53+i*29%80), period);
        for (int j = 0; j < n; ++j) {
            int y = head-(6*j+5)*unit;
            if (y >= box.h || y+5*unit <= 0) continue;
            unsigned a = j ? 190*(n-j)*(n-j)/(n*n) : 243;
            if (!j) {
                for (int v = -4*unit; v <= 4*unit; ++v)
                    for (int u = -4*unit; u <= 4*unit; ++u) {
                        float f = clamp(1-(u*u+v*v)/(16.f*unit*unit));
                        pixel(buffer, stride, x+u, y+2*unit+v, color, 90*f*f);
                    }
            }
            glyph(buffer, stride, x-3*unit/2, y, unit, i*13+j*3+(uint64_t)(t*(2+i%3)),
                  j ? color : 0xecffff, a);
        }
    }
}

static void lightning(uint8_t *buffer, int stride, double t) {
    Particles p = fx.particles[LIGHTNING];
    double period = 3+500.0/p.speed;
    float phase = wrap(t, period);
    float pulse = phase < 1.6f ? wave(phase*1.9634954) : 0;
    float power = pulse*pulse*p.density/100;
    float cx = box.w*((uint64_t)(t/period)%2 ? .65f : .34f);
    float scale = .5f+p.size/200.f;
    float rx = box.w*.23f*scale, ry = box.h*.26f*scale;
    unsigned shift = (unsigned)(wrap(t*8, 512)*256);
    unsigned step = (512u << 16)/box.w;
    int previous = -1;
    for (int y = 0; y < box.h*3/8; ++y) {
        int v = 24+y*192/box.h;
        if (!power && !fx.particles[STARS].density && v == previous) {
            memcpy(buffer + y*stride, buffer + (y-1)*stride, box.w*4);
            continue;
        }
        previous = v;
        float dy = (y-box.h*.15f)/ry;
        unsigned u = step/2 - (shift << 8) - 32768;
        for (int x = 0; x < box.w; ++x, u += step) {
            unsigned k = (u >> 16) & 511, fraction = (u >> 8) & 255;
            unsigned cloud = ((256-fraction)*mist[v][k] + fraction*mist[v][(k+1)&511]) >> 8;
            if (cloud) pixel(buffer, stride, x, y, 0x465784, cloud*p.density/220);
            if (power > 0) {
                float dx = (x-cx)/rx;
                float f = clamp(1-dx*dx-dy*dy);
                pixel(buffer, stride, x, y, 0xb5cfff, (95+cloud*.54f)*power*f*f);
            }
        }
    }
    if (power <= 0) return;
    static const int bolt[][4] = {{0,0,12,37},{12,37,-5,49},{-5,49,33,80},{33,80,21,87},
        {21,87,56,122},{56,122,49,129},{49,129,66,158},{33,80,71,79},{71,79,92,93},
        {92,93,144,105},{-5,49,-7,72},{-7,72,-46,86},{-46,86,-49,106}};
    float s = box.h/532.f*(.8f+.2f*scale);
    for (unsigned i = 0; i < sizeof bolt/sizeof bolt[0]; ++i) {
        const int *b = bolt[i];
        streak(buffer, stride, cx+b[0]*s, b[1]*s, (b[2]-b[0])*s, (b[3]-b[1])*s,
               i < 7 ? 2.6f : 1.5f, 0xe4eeff, 210*power);
    }
}

static void petal(uint8_t *buffer, int stride, float x, float y, float a, float b,
                  double angle, unsigned color, unsigned alpha) {
    float sn = wave(angle), cs = wave(angle+1.570796327);
    int left = (int)(x-a-1), top = (int)(y-a-1);
    if (left < 0) left = 0;
    if (top < 0) top = 0;
    if (x+a+1 < 0) return;
    int right = (int)(x+a+1);
    if (right >= box.w) right = box.w-1;
    if (left > right) return;
    /* Separate coverage from blending so clang can vectorize the geometry.
     * Maximum radius is 10 * 3 * 1.5 = 45 px. */
    unsigned mask[96];
    int width = (right-left+8) & ~7;
    for (int v = top; v <= y+a+1 && v < box.h; ++v) {
        for (int j = 0; j < width; ++j) {
            int u = left+j;
            float dx = u+.5f-x, dy = v+.5f-y;
            float m = (dx*cs+dy*sn)/a, n = (dy*cs-dx*sn)/b;
            float edge = 1-m*m-n*n*(1-.45f*m);
            float notch = .54f+__builtin_fabsf(n)-m;
            float coverage = clamp(.5f+(edge < notch ? edge : notch)*b*.6f);
            mask[j] = alpha*coverage;
        }
        for (int u = left; u <= right; ++u) {
            unsigned opacity = mask[u-left];
            if (opacity) pixel(buffer, stride, u, v, color, opacity);
        }
    }
}

static void particles(uint8_t *buffer, int stride, double seconds, enum Kind kind) {
    Particles p = fx.particles[kind];
    if (!p.density) return;
    double t = seconds*p.speed/100;
    float size = p.size/100.f;
    uint64_t seed = (812 + kind) ^ 0x5deece66dULL;
    unsigned count = p.density * (kind == RAIN ? 3 : kind == LEAVES ? 1 : 2);
    for (unsigned i = 0; i < count; ++i) {
        float d = bits(&seed, 24)/16777216.f;
        float x = fraction(&seed)*box.w;
        double phase = fraction(&seed);
        float r = size*(.5f+d);
        if (kind == RAIN) {
            float length = 20*r;
            float y = wrap(phase*(box.h+length)+t*(180+260*d), box.h+length);
            x = wrap(x+(box.h-y)*.18f+box.w+length, box.w+length)-length*.5f;
            streak(buffer, stride, x, y, length*.18f, -length, .55f+r*.65f, 0xacd6ff, 55+110*d);
        } else if (kind == SAKURA) {
            double angle = t*(.8+d)+i;
            double cycle = wrap(t, 11);
            double gust = cycle < 3 ? 60*(cycle-wave(cycle*2.0943951)/2.0943951) : 180;
            double drift = 180*(uint64_t)(t/11)+gust;
            float a = 10*r, b = a*(.4f+.25f*wave(angle*1.43));
            float y = wrap(phase*(box.h+2*a)+t*(23+44*d), box.h+2*a)-a;
            x = wrap(x+32+a+30*wave(angle)+t*(12+18*d)+drift*(.5+d), box.w+2*a)-a;
            petal(buffer, stride, x, y, a, b, angle+.45*wave(angle*1.7)+.5, pink[i%4], 150+105*d);
        } else if (kind == LEAVES) {
            float a = 8*r;
            double angle = t*(1+d)+i;
            float b = a*(.32f+.19f*wave(angle*1.7));
            float y = wrap(phase*(box.h+2*a)+t*(20+27*d), box.h+2*a)-a;
            x += 24*wave(angle*.8);
            float sn = wave(angle), cs = wave(angle+1.570796327);
            for (int v = (int)(y-a-1); v <= y+a+1; ++v) {
                for (int u = (int)(x-a-1); u <= x+a+1; ++u) {
                    float dx = u+.5f-x, dy = v+.5f-y;
                    float along = (dx*cs+dy*sn)/a, across = (dy*cs-dx*sn)/b;
                    float coverage = clamp(.5f+(1-along*along-across*across)*b*.5f);
                    pixel(buffer, stride, u, v, leaf_colors[i%4], 255*coverage);
                }
            }
            streak(buffer, stride, x-1.25f*a*cs, y-1.25f*a*sn, 1.9f*a*cs, 1.9f*a*sn,
                   .7f*size, 0xffdf80, 153);
        } else if (kind == STARS) {
            float y = phase*box.h*.65;
            unsigned alpha = 140 + 98*wave(t*(1+d)+i);
            for (int v = (int)(y-r-1); v <= y+r+1; ++v) {
                for (int u = (int)(x-r-1); u <= x+r+1; ++u) {
                    float dx = u+.5f-x, dy = v+.5f-y;
                    pixel(buffer, stride, u, v, 0xdeeeff, alpha*clamp(r+.5f-__builtin_sqrtf(dx*dx+dy*dy)));
                }
            }
            if (d > .94f) {
                streak(buffer, stride, x-3*r, y, 6*r, 0, .65f*size, 0xdeeeff, alpha);
                streak(buffer, stride, x, y-3*r, 0, 6*r, .65f*size, 0xdeeeff, alpha);
            }
        } else {
            float life = wrap(phase+t*(.16+.22*d), 1);
            float y = box.h*(1-life*(.45f+.55f*d));
            x += 15*wave(t*2+i)+32*life;
            streak(buffer, stride, x, y, -r, 4*r, 1.6f*r, i%3 ? 0xffbc50 : 0xff6426, 255*(1-life*life));
        }
    }
    if (kind == STARS) {
        double period = 8-p.density*.05;
        double f = wrap(t, period)/1.25;
        if (f < 1) {
            float x = box.w*(.32+((uint64_t)(t/period)*37%65)*.01-.28*f);
            float y = box.h*(.06+.45*f);
            for (int i = 0; i < 16; ++i) {
                streak(buffer, stride, x, y, 6*size, -3*size, 1.6f*size, 0xdeeeff,
                       (16-i)*15*clamp(wave(f*3.141592654)));
                x += 6*size;
                y -= 3*size;
            }
        }
    }
}

/* Full cluster coordinates. Deposits are exclusive to QNX, independent of the window crop. */
enum { DEPOSIT_SECONDS = 10 * 60 };
enum { DEPOSIT_COUNT = 5, DEPOSIT_MASK = (1u << DEPOSIT_COUNT) - 1, SCREEN_BOTTOM = 1u << DEPOSIT_COUNT };
/* Protected PRND gear-indicator zone on Cityray (1820, 445, 65x82) with 5 px margin. */
enum {
    CITYRAY_PRND_X = 1815, CITYRAY_PRND_Y = 440,
    CITYRAY_PRND_W = 75, CITYRAY_PRND_H = 92
};
static double deposit_start[DEPOSIT_COUNT];
static float rim(float x) {
    if (fx.deposits & SCREEN_BOTTOM) return MAX_H;
    static const int heights[] = {474, 473, 472, 469, 466, 461, 457, 452, 448, 445, 442, 440, 439, 438, 437};
    float t = ((x < 960 ? x : 1920-x)-560)/10;
    if (t <= 0) return 474;
    if (t >= 14) return 437;
    int i = (int)t;
    return heights[i]+(heights[i+1]-heights[i])*(t-i);
}

static float growth(int i, double now) {
    return fx.deposits & (1u << i) ? clamp((now-deposit_start[i])/DEPOSIT_SECONDS) : 0;
}

/* Leave the tachometer and the centre of the G636 panel clear. */
static double landing_x(uint64_t *seed) {
    double u = fraction(seed);
    if (fx.deposits & SCREEN_BOTTOM) return u*MAX_W;
    double x = u*(MAX_W-270-220);
    if (x >= 195) x += 270;
    if (x >= 850) x += 220;
    return x;
}

/* Replay the same landings as the pile grows, so settled items never jump. */
static void scatter(uint64_t *seed, uint8_t *depth, float *x, float *y, double *angle) {
    int pos = (int)landing_x(seed);
    int bin = pos/10;
    *x = pos;
    int flat = fx.deposits & SCREEN_BOTTOM;
    *angle = (fraction(seed)-.5)*(flat ? 1.9 : 1.15);
    *angle += bits(seed, 1)*3.141592654;
    float tilt = __builtin_fabsf(wave(*angle));
    if (flat) {
        *y = MAX_H - 2 - 2.5f*tilt - depth[bin]*.85f;
    } else {
        float slope = (rim(pos+5)-rim(pos-5))*.1f;
        *angle += slope;
        *y = rim(pos) - 3 - 3*tilt - depth[bin]*.55f - __builtin_fabsf(slope);
    }
    if (depth[bin] < 4) ++depth[bin];
}

static void puddles(uint8_t *buffer, int stride, float rain) {
    uint64_t seed = 0x51b93a;
    for (int i = 0; i < 53; ++i) {
        float x = landing_x(&seed);
        float start = i ? fraction(&seed)*.72f : 0;
        float amount = clamp((rain-start)/(1-start));
        float r = (5 + 59*fraction(&seed))*__builtin_sqrtf(amount);
        float height = (1.3f + 2.7f*fraction(&seed))*amount;
        float phase = fraction(&seed)*6.28;
        if (amount <= 0) continue;
        int left = x > r ? (int)(x-r) : 0;
        for (int u = left; u < x+r && u < MAX_W; ++u) {
            float dx = (u+.5f-x)/r;
            float h = height*clamp(1-dx*dx)*(.82f+.18f*wave(u*.25+phase));
            int bottom = (int)__builtin_ceilf(rim(u+.5f));
            for (int v = 0; v < h; ++v) {
                unsigned color = v+1 >= h && wave(u*.47+phase) > .3f ? 0xbef0ff : 0x508dbe;
                pixel(buffer, stride, u-box.x, bottom-1-v-box.y, color, 195*clamp(h-v));
            }
        }
    }
}

static void deposits(uint8_t *buffer, int stride, double now) {
    static const int banks[] = {48, 147, 518, 616, 730, 805, 1130, 1220, 1320, 1450, 1560, 1660, 1770, 1870};
    /* Cityray spans the full width. Atlas leaves gaps around the instruments. */
    int flat = fx.deposits & SCREEN_BOTTOM;
    int count = flat ? MAX_W/80 : (int)(sizeof banks / sizeof banks[0]);
    float rain = growth(1, now), snow = growth(0, now);
    int codes = (int)(count*10*growth(4, now));
    int items = flat ? 260 : 195;
    int petals = (int)(items*growth(3, now));
    int leaves = (int)(items*growth(2, now));
    /* Snow and rain grow continuously. Cache them only once settled.
     * Other deposits change only when another item lands. */
    int settled = (rain == 0 || rain == 1) && (snow == 0 || snow == 1);
    typedef struct { int stride, codes, petals, leaves, snow, rain; } DepositKey;
    static DepositKey last;
    DepositKey key = {stride, codes, petals, leaves, settled && snow == 1, settled && rain == 1};
    int hit = deposit_count && deposit_count < CACHE_LIMIT && !memcmp(&key, &last, sizeof key);
    if (!hit) {
        deposit_count = 0;
        last = key;
    }
    record_deposits = settled && !hit;
    if (settled && hit) rain = snow = 0;
    if (rain > 0) puddles(buffer, stride, rain);
    if (snow > 0) {
        for (int i = 0; i < count; ++i) {
            int center = flat ? 40 + i*80 : banks[i];
            float r = (48+i*13%22)*(.35f+.65f*snow);
            float height = snow*(7+i*5%6);
            for (int x = (int)(center-r); x < center+r; ++x) {
                float u = (x+.5f-center)/r;
                float h = height*(1-u*u)*(.84f+.16f*wave(7*u+i+7.853981634));
                float bottom = rim(x+.5f);
                for (int y = (int)(bottom-h); y < bottom; ++y) {
                    float coverage = clamp(y+1-bottom+h)*clamp(bottom-y);
                    pixel(buffer, stride, x-box.x, y-box.y, 0xe2f3ff, 237*coverage);
                }
            }
        }
    }
    if (hit) {
        for (unsigned i = 0; i < deposit_count; ++i) {
            unsigned rgba = deposit_cache[i].rgba;
            blend(buffer + deposit_cache[i].offset, rgba, rgba >> 24);
        }
        return;
    }
    record_deposits = 1;
    for (int i = 0; i < codes; ++i) {
        int bank = i%count;
        int center = flat ? 40 + bank*80 : banks[bank];
        int x = center + (i/count*7+bank*3)%10*9-43;
        int y = (int)rim(x+2)-6-(i*11%4);
        glyph(buffer, stride, x-box.x, y-box.y, 1, i*5, neon[fx.cyber_color], 220);
        streak(buffer, stride, x-box.x-1, rim(x)-box.y-1, 5, 0, 1, neon[fx.cyber_color], 135);
    }
    uint8_t depth[MAX_W/10] = {0};
    uint64_t seed = 0x63ac18;
    for (int i = 0; i < petals; ++i) {
        float x, y;
        double angle;
        scatter(&seed, depth, &x, &y, &angle);
        petal(buffer, stride, x-box.x, y-box.y, 5.7f, 2.8f, angle, pink[i%4], 245);
    }
    seed = 0xc13e73;
    memset(depth, 0, sizeof depth);
    for (int i = 0; i < leaves; ++i) {
        float x, y;
        double angle;
        scatter(&seed, depth, &x, &y, &angle);
        float sn = wave(angle), cs = wave(angle+1.570796327);
        for (int v = (int)y-6; v <= y+6; ++v) {
            for (int u = (int)x-6; u <= x+6; ++u) {
                float dx = u+.5f-x, dy = v+.5f-y;
                float along = (dx*cs+dy*sn)/6, across = (dy*cs-dx*sn)/2.4f;
                float a = clamp(.5f+(1-along*along-across*across)*1.2f);
                pixel(buffer, stride, u-box.x, v-box.y, leaf_colors[i%4], 255*a);
            }
        }
        streak(buffer, stride, x-box.x-6*cs, y-box.y-6*sn, 10*cs, 10*sn, .8f, 0xffdf80, 153);
    }
    record_deposits = 0;
}

static void clear_rect(uint8_t *buffer, int stride, int rx, int ry, int rw, int rh) {
    int left = rx - box.x, top = ry - box.y;
    int right = left + rw, bottom = top + rh;
    if (left < 0) left = 0;
    if (top < 0) top = 0;
    if (right > box.w) right = box.w;
    if (bottom > box.h) bottom = box.h;
    if (left >= right || top >= bottom) return;
    unsigned bytes = (unsigned)(right - left) * 4;
    for (int y = top; y < bottom; ++y)
        memset(buffer + y*stride + left*4, 0, bytes);
}

/* GaugeFrame.java: two strips, each row starts with uint16 offset, count, then straight ARGB. */
enum { GAUGE_W = 450, GAUGE_H = MAX_H };
static Bounds strips[2];
static uint32_t gauges[8 + 2 * GAUGE_H * (GAUGE_W + 1)];
static uint32_t gauge_pixels[2 * GAUGE_H][GAUGE_W];
static int show_gauges;

/* Full frames start transparent. Deltas also copy zeros to erase the old marker. */
static int apply_gauges(unsigned bytes, int delta) {
    if (bytes % 4 || (delta && !show_gauges)) return 0;
    if (!bytes) {
        if (!delta) show_gauges = 0;
        return 1;
    }
    unsigned words = bytes / 4, pos = 0;
    if (!delta) {
        if (bytes < sizeof strips) return 0;
        memcpy(strips, gauges, sizeof strips);
        pos = sizeof strips / 4;
        memset(gauge_pixels, 0, sizeof gauge_pixels);
    }
    for (int side = 0; side < 2; ++side) {
        Bounds r = strips[side];
        if (r.w < 1 || r.h < 1 || r.w > GAUGE_W || r.h > GAUGE_H ||
                r.x < 0 || r.y < 0 || r.x > MAX_W-r.w || r.y > MAX_H-r.h) return 0;
        for (int y = 0; y < r.h; ++y) {
            if (pos >= words) return 0;
            unsigned span = gauges[pos++], count = span >> 16, left = span & 65535;
            if (left + count > (unsigned)r.w || count > words - pos) return 0;
            if (count) memcpy(gauge_pixels[side * GAUGE_H + y] + left, gauges + pos, count * 4);
            pos += count;
        }
    }
    if (pos != words) return 0;
    show_gauges = 1;
    return 1;
}

static void draw_gauges(uint8_t *buffer, int stride) {
    for (int side = 0; side < 2; ++side) {
        Bounds r = strips[side];
        for (int y = 0; y < r.h; ++y) {
            uint8_t *dst = buffer + (r.y + y) * stride + 4 * r.x;
            const uint32_t *src = gauge_pixels[side * GAUGE_H + y];
            for (int i = 0; i < r.w; ++i) {
                unsigned argb = src[i];
                if (argb >> 24) blend(dst + 4 * i, argb & 0xffffff, argb >> 24);
            }
        }
    }
}

static void render_effects(uint8_t *buffer, int stride, double seconds) {
    if (stride == box.w*4) memset(buffer, 0, stride*box.h);
    else for (int y = 0; y < box.h; ++y) memset(buffer + y*stride, 0, box.w*4);
    particles(buffer, stride, seconds, STARS);
    if (fx.particles[LIGHTNING].density) lightning(buffer, stride, seconds);
    if (fx.particles[CYBER].density) cyber(buffer, stride, seconds);
    if (fx.fog) fog(buffer, stride, seconds);
    if (fx.lights) fireflies(buffer, stride, seconds);
    uint64_t seed = 636 ^ 0x5deece66dULL;
    float size = fx.size / 100.f;
    float margin = size * 3.1f > 4 ? size * 3.1f : 4;
    double period = box.h + 2 * margin;
    for (unsigned i = 0; i < fx.density * 3; ++i) {
        float depth = bits(&seed, 24) / 16777216.f;
        float cx = fraction(&seed)*box.w + 13 * wave(seconds*(0.4 + depth*0.3) + i);
        float cy = wrap(fraction(&seed)*period + seconds*fx.speed/100*(12+depth*28), period) - margin;
        float radius = (0.9f + depth*2.2f)*size;
        for (int y = (int)(cy-radius-1); y <= cy+radius+1; ++y) {
            if (y < 0 || y >= box.h) continue;
            uint8_t *row = buffer + y*stride;
            for (int x = (int)(cx-radius-1); x <= cx+radius+1; ++x) {
                if (x < 0 || x >= box.w) continue;
                float dx = x+0.5f-cx, dy = y+0.5f-cy;
                float coverage = clamp(radius + 0.5f - __builtin_sqrtf(dx*dx + dy*dy));
                unsigned a = (70 + (int)(150*depth)) * coverage;
                if (!a) continue;
                uint8_t *p = row + x*4;
                for (int c = 0; c < 4; ++c) {
                    p[c] = (p[c]*(255-a) + 255*a + 127)/255;
                }
            }
        }
    }
    particles(buffer, stride, seconds, RAIN);
    particles(buffer, stride, seconds, LEAVES);
    particles(buffer, stride, seconds, SPARKS);
    particles(buffer, stride, seconds, SAKURA);
    if (fx.deposits & DEPOSIT_MASK) deposits(buffer, stride, seconds);
    if (show_gauges) draw_gauges(buffer, stride);
    if (fx.deposits & SCREEN_BOTTOM)
        clear_rect(buffer, stride, CITYRAY_PRND_X, CITYRAY_PRND_Y, CITYRAY_PRND_W, CITYRAY_PRND_H);
}

static uint32_t table[256];
static uint32_t crc(const void *data, unsigned size) {
    const uint8_t *p = data;
    uint32_t v = ~0u;
    while (size--) v = table[(v ^ *p++) & 255] ^ (v >> 8);
    return ~v;
}

static int receive(int fd, void *data, unsigned length, uint64_t deadline) {
    uint8_t *p = data;
    while (length) {
        uint64_t now = now_ms();
        struct pollfd f = {fd, POLLIN, 0};
        if (now >= deadline || poll(&f, 1, (int)(deadline-now)) <= 0) return 0;
        long n = read(fd, p, length);
        if (n <= 0) return 0;
        length -= n;
        p += n;
    }
    return 1;
}

static int valid_effects(void) {
    for (int i = 0; i < KIND_COUNT; ++i) {
        Particles p = fx.particles[i];
        if (p.density > 100 || p.size < 25 || p.size > 300 || p.speed < 25 || p.speed > 300) return 0;
    }
    return (fx.deposits & ~SCREEN_BOTTOM) < (1u << DEPOSIT_COUNT) && fx.cyber_color <= 2 &&
        fx.cyber_length >= 25 && fx.cyber_length <= 200 && fx.density <= 100 && fx.size >= 25 && fx.size <= 300 &&
        fx.speed >= 25 && fx.speed <= 300 && fx.shade <= 300 &&
        fx.width <= 100 && fx.sides <= 15 && fx.alpha <= 255 &&
        fx.lights <= 100 && fx.light_size >= 25 && fx.light_size <= 300 &&
        fx.light_speed >= 25 && fx.light_speed <= 300 && fx.fog <= 100 &&
        fx.fog_speed >= 25 && fx.fog_speed <= 300;
}

static void log_status(const char *text) {
    write(2, text, strlen(text));
}

/* Absolute deadlines keep the fractional 60 Hz period despite millisecond poll(). */
static uint64_t next_frame(uint64_t start, uint64_t now) {
    uint64_t index = (now - start) * FPS / 1000 + 1;
    return start + (index * 1000 + FPS - 1) / FPS;
}

static void session(int fd) {
    int opened = 0, direct = 0, local = 0, loaded = 0, active = 0, wallpaper = 0;
    show_gauges = 0;
    fx.deposits = 0;
    uint64_t start = now_ms(), deadline = start + TIMEOUT_MS, next = deadline;
    for (;;) {
        uint64_t now = now_ms();
        if (now >= deadline) return;
        // With gauges Android clocks the whole overlay, including effects.
        int autonomous = active && !show_gauges;
        if (autonomous && now >= next) {
            if (!post_frame(&overlay, (now-start)/1000.0)) {
                log_status("Screen: animation post failed\n");
                return;
            }
            next = next_frame(start, now);
            now = now_ms();
            if (now >= deadline) return;
        }
        uint64_t until = autonomous && next < deadline ? next : deadline;
        struct pollfd f = {fd, POLLIN, 0};
        int ready = poll(&f, 1, until > now ? (int)(until-now) : 0);
        if (ready < 0) return;
        if (!ready) continue;
        Header h;
        if (!receive(fd, &h, sizeof h, deadline) || h.magic != MAGIC ||
            h.header_crc != crc(&h, 20) || h.flags) return;
        unsigned reply = ACK;
        if (!opened) {
            struct { Bounds bounds; int32_t mode; GaugePlacement places[2]; } request = {0};
            direct = h.type == DIRECT;
            if ((!direct && h.type != OPEN) || (h.length != (direct ? 20 : sizeof box) && !(direct && h.length == sizeof request)) ||
                    !receive(fd, &request, h.length, deadline) || h.crc != crc(&request, h.length)) return;
            box = request.bounds;
            if (box.w < 1 || box.w > MAX_W || box.h < 1 || box.h > MAX_H ||
                    box.x < 0 || box.x > MAX_W-box.w || box.y < 0 || box.y > MAX_H-box.h) return;
            local = direct && request.mode >= LOCAL_FIRST;
            if (direct && h.length != (local ? sizeof request : 20)) return;
            if (!select_display() || (direct && !open_masks(request.mode, request.places)) ||
                    ((!direct || local) && !create_plane(&overlay, box, local ? MASK_PLANES : z+1, 3, -1, 0))) {
                log_status("Screen: window setup failed\n");
                return;
            }
            opened = 1;
            reply = READY;
        } else if (h.type == BASE && (!direct || (local && !h.length))) {
            unsigned bytes = box.w*box.h*4;
            if (!h.length && !h.crc) {
                memset(source, 0, bytes);
            } else if (h.length != bytes || !receive(fd, source, bytes, deadline)
                    || h.crc != crc(source, bytes)) return;
            show_gauges = 0;
            wallpaper = h.length != 0;
            loaded = 1;
            active = 0;
        } else if (h.type == EFFECTS && loaded) {
            deposit_count = 0;
            Effects old = fx;
            if (h.length != sizeof fx || !receive(fd, &fx, sizeof fx, deadline) ||
                    h.crc != crc(&fx, sizeof fx) || !valid_effects()) return;
            int need_base = wallpaper || (fx.shade && fx.width && fx.sides);
            if (!need_base && base.handle) {
                if (screen_destroy_window(base.handle)) return;
                base = (Plane){0};
            }
            if (need_base && !base.handle && !create_plane(&base, box, z, 3, -1, 0)) return;
            if (need_base && (!active || fx.shade != old.shade || fx.width != old.width ||
                    fx.sides != old.sides || fx.alpha != old.alpha) && !post_frame(&base, 0)) {
                log_status("Screen: background post failed\n");
                return;
            }
            double seconds = (now_ms()-start)/1000.0;
            for (int i = 0; i < DEPOSIT_COUNT; ++i) {
                if (fx.deposits & ~old.deposits & (1u << i)) deposit_start[i] = seconds;
            }
            if (!post_frame(&overlay, seconds)) {
                log_status("Screen: first post failed\n");
                return;
            }
            log_status("effects applied\n");
            active = fx.density || fx.lights || fx.fog;
            for (int i = 0; i < KIND_COUNT; ++i) active |= fx.particles[i].density != 0;
            next = next_frame(start, now_ms());
            loaded = 2;
        } else if ((h.type == GAUGES || h.type == GAUGE_DELTA) && !direct && loaded == 2 && !wallpaper &&
                   display == 2 && box.w == MAX_W && box.h == MAX_H) {
            if (h.length > sizeof gauges || !receive(fd, gauges, h.length, deadline) ||
                    h.crc != crc(gauges, h.length) || !apply_gauges(h.length, h.type == GAUGE_DELTA)) return;
            if (!post_frame(&overlay, (now_ms()-start)/1000.0)) return;
            if (!show_gauges) next = next_frame(start, now_ms());
        } else if (h.type == PING && !h.length && !h.crc) {
            reply = PONG;
        } else if (h.type == BYE) {
            return;
        } else return;
        Header ack = {MAGIC, reply, 0, h.seq, 0, 0, 0};
        ack.header_crc = crc(&ack, 20);
        if (write(fd, &ack, sizeof ack) != sizeof ack) return;
        deadline = now_ms() + TIMEOUT_MS;
        alarm(8);
    }
}

static int number(const char *s) {
    int neg = *s == '-';
    if (neg) ++s;
    int n = 0;
    if (!*s) return 999;
    while (*s) {
        if (*s < '0' || *s > '9' || n > 100) return 999;
        n = n*10 + *s++ - '0';
    }
    return neg ? -n : n;
}

int main(int argc, char **argv) {
    if (argc == 2 && strlen(argv[1]) == 9 && !memcmp(argv[1], "--version", 9)) {
        const char version[] = "atlasdim-background/13\n";
        write(1, version, sizeof version - 1);
        return 0;
    }
    if (argc != 7) return 2;
    display = number(argv[1]);
    z = number(argv[2]);
    if (display < 1 || display > 2 || z < -100 || z >= 100 || (display == 1 && z+1 >= 3)) return 2;
    for (int i = 0; i < 4; ++i) {
        int octet = number(argv[i+3]);
        if (octet < 0 || octet > 255) return 2;
        peer |= (unsigned)octet << (8*i);
    }
    for (unsigned i = 0; i < 256; ++i) {
        uint32_t v = i;
        for (int j = 0; j < 8; ++j) v = (v >> 1) ^ ((v & 1) ? 0xedb88320u : 0);
        table[i] = v;
    }
    init_glow();
    init_fog();
    signal(SIGPIPE, SIG_IGN);
    int server = socket(AF_INET, SOCK_STREAM, 0), one = 1;
    struct sockaddr_in addr = {0};
#if defined(__APPLE__) || defined(__QNXNTO__) || defined(ATLAS_QNX_CROSS)
    addr.sin_len = sizeof addr;
#endif
    addr.sin_family = AF_INET;
    addr.sin_port = htons(PORT);
#ifdef ATLAS_HOST_TEST
    addr.sin_addr.s_addr = htonl(INADDR_LOOPBACK);
#endif
    if (server < 0 || setsockopt(server, SOL_SOCKET, SO_REUSEADDR, &one, sizeof one)
            || bind(server, (void *)&addr, sizeof addr) || listen(server, 1)) return 3;
    for (;;) {
        unsigned length = sizeof addr;
        int fd = accept(server, (void *)&addr, &length);
        if (fd < 0) return 4;
        if (addr.sin_addr.s_addr == peer) {
            alarm(8);
            session(fd);
            close_windows();
            alarm(0);
            log_status("session closed\n");
        }
        close(fd);
    }
}
