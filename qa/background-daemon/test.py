"""Run from the repository root. Real TCP and renderer, mock Screen only."""
import os
import socket
import struct
import subprocess
import tempfile
import time
import zlib
from pathlib import Path

MAGIC = 0x31504347
OPEN, BASE, EFFECTS, READY = range(64, 68)
bounds = struct.pack('<4i', 0, 0, 1920, 532)
pixels = bytes([20, 40, 100, 255]) * (1920 * 532)


def connect():
    for _ in range(100):
        try:
            return socket.create_connection(('127.0.0.1', 50211), timeout=5)
        except ConnectionRefusedError:
            time.sleep(.025)
    raise RuntimeError('server did not start')


def send(s, kind, body=b'', reply=17, corrupt=False):
    header = struct.pack('<IHHIII', MAGIC, kind, 0, 1, len(body), zlib.crc32(body) ^ corrupt)
    s.sendall(header + struct.pack('<I', zlib.crc32(header)))
    s.sendall(body)
    if reply is None:
        assert not s.recv(1)
        return
    ack = s.recv(24, socket.MSG_WAITALL)
    assert struct.unpack('<IHHIIII', ack) == (MAGIC, reply, 0, 1, 0, 0, zlib.crc32(ack[:20]))


def effects(*base, mask=0, bottom=False):
    extra = [v for bit in (8, 16, 32, 64, 128, 256, 512) for v in (100 if mask & bit else 0, 300, 300)]
    deposits = (mask & 1) | ((mask >> 2) & 6) | ((mask >> 4) & 8) | ((mask >> 5) & 16)
    if bottom:
        deposits |= 32
    return struct.pack('<36I', *base, *extra, deposits, 1, 200)


def test(proc):
    def line():
        return proc.stdout.readline().strip()

    def static_frame():
        base = line().split()
        assert base[0] == 'BASE'
        assert line() == 'POST 0 0 0 0 0 0 0', 'effects window must be transparent'
        return base[2:]

    with connect() as s:
        send(s, OPEN, bounds, READY)
        send(s, BASE, pixels)
        send(s, EFFECTS, effects(0, 100, 100, 300, 60, 1, 255, 0, 100, 100, 0, 100))
        assert static_frame() == ['0', '100', '40', '20', '255']
        send(s, BASE)
        send(s, EFFECTS, effects(0, 100, 100, 300, 60, 1, 255, 0, 100, 100, 0, 100))
        assert static_frame() == ['0', '0', '0', '0', '0']
        send(s, EFFECTS, effects(0, 100, 100, 0, 60, 1, 255, 0, 100, 100, 0, 100))
        assert line() == 'DROP BASE'
        assert line() == 'POST 0 0 0 0 0 0 0'
        send(s, BASE, pixels)
        for mask in range(1, 1024):
            snow = 100 if mask & 1 else 0
            lights = 100 if mask & 2 else 0
            fog = 100 if mask & 4 else 0
            send(s, EFFECTS, effects(snow, 300, 300, 300, 100, 15, 0,
                                         lights, 300, 300, fog, 300, mask=mask))
            if mask == 1:
                assert line() == 'BASE 0 0 0 0 0 0'
            posts = [line().split() for _ in range(3)]
            assert all(p[0] == 'POST' for p in posts), 'unexpected base redraw'
            if mask == 1:
                assert all(int(p[-1]) > 0 for p in posts), 'no white snow along shaded edge'
            frames = {p[1] for p in posts}
            assert len(frames) == 3, mask
        send(s, 3, reply=4)
        send(s, 5, reply=None)
        last = line()
        while last.startswith('POST'):
            last = line()
        assert last == 'DROP BASE' and line() == 'CLOSE'
    with connect() as s:
        send(s, OPEN, struct.pack('<4i', 1, 0, 1920, 532), None)
    with connect() as s:
        send(s, OPEN, bounds, READY)
        send(s, BASE, pixels, None, corrupt=True)
        assert line() == 'CLOSE'
    with connect() as s:
        send(s, OPEN, bounds, READY)
        send(s, BASE, pixels)
        send(s, EFFECTS, effects(10, 0, 100, 0, 0, 0, 255, 0, 100, 100, 0, 100), None)
        assert line() == 'CLOSE'
    with connect() as s:
        send(s, OPEN, bounds, READY)
        send(s, BASE, pixels)
        send(s, EFFECTS, effects(0, 100, 100, 0, 0, 0, 128, 0, 100, 100, 0, 100))
        assert static_frame() == ['50', '50', '20', '10', '128']
        s.sendall(b'x')
        assert not s.recv(1) and line() == 'DROP BASE' and line() == 'CLOSE'
    with connect() as s:
        send(s, OPEN, bounds, READY)
    assert line() == 'CLOSE'
    print('PASS render, all 1024 effect combinations, BGRA, opacity, CRC, bounds, settings, timeout, EOF, reconnect')


def direct_masks(exe):
    server = subprocess.Popen([exe, '2', '0', '127', '0', '0', '1'], stdout=subprocess.PIPE,
                              text=True, env=dict(os.environ, TEST_DIRECT='1', UBSAN_OPTIONS='halt_on_error=1'))
    try:
        for mode, alphas in enumerate(([120], [120]*4, [120, 96, 78, 66], [120], [120], [120, 0],
                                   [120, 96, 78, 66, 57, 51, 46, 42],
                                   [120, 96, 78, 66, 57, 51, 46, 42, 38, 35, 32, 30, 28, 27, 25, 24]), 1):
            with connect() as s:
                send(s, 0x44, bounds + struct.pack('<i', mode), READY)
                for z, alpha in enumerate([255, *alphas]):
                    center = mode == 6 and z == 2
                    rect = '480 133 960 266' if center else '0 0 1920 532'
                    alpha_mode = mode - 4 if z == 1 and mode in (4, 5) else -1
                    buffer = '1 1' if mode == 8 else ' '.join(rect.split()[2:])
                    expected = f'MASK {z} {rect} {buffer} {0 if center else 3} {alpha_mode} {alpha}'
                    assert server.stdout.readline().strip() == expected
                send(s, 3, reply=4)
                if mode == 1:
                    send(s, BASE, reply=None)
                elif mode == 2:
                    assert not s.recv(1)  # Timeout without heartbeat.
                elif mode != 3:
                    send(s, 5, reply=None)
            assert server.stdout.readline().strip() == 'CLOSE'
        for mode in (0, 15):
            with connect() as s:
                send(s, 0x44, bounds + struct.pack('<i', mode) + (bytes(36) if mode == 15 else b''), None)
            assert server.stdout.readline().strip() == 'CLOSE'
        print('PASS direct masks, geometry, alpha modes, SOURCE, no frames, EOF, timeout, invalid mode', flush=True)
    finally:
        server.terminate()
        server.wait()


with tempfile.TemporaryDirectory() as tmp:
    exe = str(Path(tmp) / 'background')
    for source in ('qa/background-daemon/deposits.c', 'qnx/src/background.c'):
        subprocess.run(['cc', '-DATLAS_HOST_TEST', '-Wall', '-Wextra', '-Werror', '-O2',
                        '-fsanitize=address,undefined', source,
                        'qa/background-daemon/screen_mock.c', '-lm', '-o', exe], check=True)
        if source.endswith('deposits.c'):
            subprocess.run([exe], check=True, env=dict(os.environ, UBSAN_OPTIONS='halt_on_error=1'))
    assert subprocess.check_output([exe, '--version']).strip() == b'atlasdim-background/17'
    direct_masks(exe)
    server = subprocess.Popen([exe, '2', '0', '127', '0', '0', '1'], stdout=subprocess.PIPE,
                              text=True, env=dict(os.environ, TEST_LOCAL='1', UBSAN_OPTIONS='halt_on_error=1'))
    try:
        for style in range(6):
            with connect() as s:
                send(s, 0x44, bounds + struct.pack('<10i', 9+style, 676, 254, 100, 0, 676, 254, 100, 0, 16), READY)
                send(s, BASE)
                send(s, EFFECTS, effects(0, 100, 100, 0, 0, 0, 255, 0, 100, 100, 0, 100))
                assert server.stdout.readline().split()[1] == '0'
                send(s, 3, reply=4)
                try:
                    send(s, 0x45 if style % 2 else BASE, b'1234', None)
                except ConnectionResetError:  # Header rejected with unread payload.
                    pass
            assert server.stdout.readline().strip() == 'CLOSE'
        with connect() as s:
            send(s, 0x44, bounds + struct.pack('<10i', 9, 430, 200, 75, 0, 710, 266, 150, 0, 16), READY)
            send(s, 5, reply=None)
        assert server.stdout.readline().strip() == 'CLOSE'
        for style in range(6):
            with connect() as s:
                send(s, 0x44, bounds + struct.pack('<10i', 9+style, 696, 382, 100, 1, 525, 45, 100, 3, 16), READY)
                send(s, 5, reply=None)
            assert server.stdout.readline().strip() == 'CLOSE'
            with connect() as s:
                # RPM across the centre, speed to its left.
                send(s, 0x44, bounds + struct.pack('<10i', 9+style, 1000, 120, 100, 1, 1400, 300, 100, 1, 16), READY)
                send(s, 5, reply=None)
            assert server.stdout.readline().strip() == 'CLOSE'
        print('PASS local gauge masks, all styles, clear centre, no opaque base', flush=True)
    finally:
        server.terminate()
        server.wait()
    server = subprocess.Popen([exe, '2', '3', '127', '0', '0', '1'], stdout=subprocess.PIPE,
                              text=True, env=dict(os.environ, TEST_LOCAL='1', TEST_OVERLAY='1', UBSAN_OPTIONS='halt_on_error=1'))
    try:
        for style in range(6):
            with connect() as s:
                send(s, 0x44, bounds + struct.pack('<10i', 9+style, 606, 285, 100, 0, 153, 485, 100, 1, -16 if style % 2 else 16), READY)
                send(s, BASE)
                send(s, EFFECTS, effects(0, 100, 100, 0, 0, 0, 255, 0, 100, 100, 0, 100, bottom=True))
                assert server.stdout.readline().split()[1] == '0'
                send(s, 3, reply=4)
                send(s, 5, reply=None)
            assert server.stdout.readline().strip() == 'CLOSE'
        bits = bytearray(1920*532//8)
        for x, y in [(400, 200), (415, 207), (1820, 460)]:
            bits[y*240+x//8] |= 1 << (x % 8)
        for count, contour in [(0, b''), (4, bits), (16, bits), (-2, bits), (-4, bits), (-16, bits)]:
            with connect() as s:
                send(s, 0x44, bounds + struct.pack('<10i', 9, 606, 285, 100, 0, 153, 485, 100, 1, count) + contour, READY)
                send(s, BASE)
                send(s, EFFECTS, effects(0, 100, 100, 0, 0, 0, 255, 0, 100, 100, 0, 100, bottom=True))
                first = 20 if not count else 4 if count > 0 else 3 + count
                assert server.stdout.readline().strip() == f'LAYERS {abs(count)} {first}'
                send(s, 5, reply=None)
            assert server.stdout.readline().strip() == 'CLOSE'
        for invalid in (17, -17, -2147483648):
            with connect() as s:
                send(s, 0x44, bounds + struct.pack('<10i', 9, 606, 285, 100, 0, 153, 485, 100, 1, invalid), None)
            assert server.stdout.readline().strip() == 'CLOSE'
        print('PASS Cityray DIRECT 9-14 masks, transparent effects and PRND cutout', flush=True)
    finally:
        server.terminate()
        server.wait()
    for display, z in [('1', '2'), ('1', '3'), ('2', '100')]:
        assert subprocess.run([exe, display, z, '127', '0', '0', '1']).returncode == 2
    server = subprocess.Popen([exe, '2', '3', '127', '0', '0', '1'],
                              stdout=subprocess.PIPE, text=True,
                              env=dict(os.environ, TEST_OVERLAY='1', UBSAN_OPTIONS='halt_on_error=1'))
    try:
        with connect() as s:
            send(s, OPEN, bounds, READY)
            send(s, BASE)
            send(s, EFFECTS, effects(0, 100, 100, 0, 0, 0, 255, 0, 100, 100, 0, 100))
            assert server.stdout.readline().strip() == 'POST 0 0 0 0 0 0 0'
            send(s, 0x46, reply=None)
            assert server.stdout.readline().strip() == 'CLOSE'
        with connect() as s:
            send(s, OPEN, bounds, READY)
            send(s, BASE)
            send(s, EFFECTS, effects(0, 100, 100, 0, 0, 0, 255, 0, 100, 100, 0, 100))
            assert server.stdout.readline().strip() == 'POST 0 0 0 0 0 0 0'
            send(s, 0x45, reply=None)
            assert server.stdout.readline().strip() == 'CLOSE'
        with connect() as s:
            send(s, OPEN, bounds, READY)
            send(s, BASE)
            send(s, EFFECTS, effects(0, 100, 100, 0, 0, 0, 255, 0, 100, 100, 100, 100, bottom=True))
            post = server.stdout.readline().split()
            assert post[0] == 'POST' and int(post[1]) != 0
            send(s, EFFECTS, effects(100, 100, 100, 0, 0, 0, 255, 0, 100, 100, 0, 100, mask=1, bottom=True))
            post = server.stdout.readline().split()
            assert post[0] == 'POST' and int(post[-1]) > 0
            print('PASS Cityray single transparent plane dpy-2 z=4, fog/snow with PRND cutout', flush=True)
    finally:
        server.terminate()
        server.wait()
    server = subprocess.Popen([exe, '2', '0', '127', '0', '0', '1'], stdout=subprocess.PIPE,
                              text=True, env=dict(os.environ, UBSAN_OPTIONS='halt_on_error=1'))
    try:
        test(server)
        assert server.poll() is None
    finally:
        server.terminate()
        server.wait()
