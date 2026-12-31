#!/usr/bin/env python3
"""Generate SVG diagrams for the plant-rotator v0 whitepaper."""

from pathlib import Path

OUT = Path(__file__).resolve().parent

INK = "#1c2430"
MUTED = "#5b6570"
PAPER = "#f6f3ec"
CARD = "#fffdf8"
GREEN = "#2f6f4e"
GREEN_LT = "#d7eadc"
BLUE = "#2b5f8a"
BLUE_LT = "#d6e4f0"
ORANGE = "#c46b2c"
ORANGE_LT = "#f6e0cc"
RED = "#b23a3a"
GOLD = "#b8860b"
SLATE = "#3d4a57"


def svg(w, h, body, title):
    return f'''<?xml version="1.0" encoding="UTF-8"?>
<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}" role="img" aria-label="{title}">
  <title>{title}</title>
  <rect width="{w}" height="{h}" fill="{PAPER}"/>
  <style>
    text {{ font-family: "DejaVu Sans", "Liberation Sans", sans-serif; fill: {INK}; }}
    .h {{ font-size: 22px; font-weight: 700; }}
    .s {{ font-size: 13px; fill: {MUTED}; }}
    .l {{ font-size: 13px; }}
    .lb {{ font-size: 13px; font-weight: 700; }}
    .xs {{ font-size: 11px; fill: {MUTED}; }}
    .pin {{ font-size: 12px; font-family: "DejaVu Sans Mono", monospace; }}
  </style>
  {body}
</svg>
'''


def box(x, y, w, h, fill, stroke=INK, r=10):
    return (
        f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{r}" '
        f'fill="{fill}" stroke="{stroke}" stroke-width="1.6"/>'
    )


DEFS = f'''
  <defs>
    <marker id="arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="8" markerHeight="8" orient="auto-start-reverse">
      <path d="M 0 0 L 10 5 L 0 10 z" fill="{INK}"/>
    </marker>
  </defs>
'''


def write(name, content):
    path = OUT / name
    path.write_text(content, encoding="utf-8")
    print("wrote", path.name)


def hero():
    body = DEFS + f'''
  <text class="h" x="36" y="42">ESP32 plant rotator — v0 design</text>
  <text class="s" x="36" y="66">Battery FireBeetle. Friction-drive lazy susan. Quarter-turns in daylight. Daily hall homing.</text>

  <rect x="36" y="96" width="150" height="200" rx="6" fill="#dceaf6" stroke="{BLUE}" stroke-width="2"/>
  <line x1="111" y1="96" x2="111" y2="296" stroke="{BLUE}" stroke-width="2"/>
  <line x1="36" y1="196" x2="186" y2="196" stroke="{BLUE}" stroke-width="2"/>
  <text class="lb" x="58" y="322">Window light</text>
  <path d="M 196 196 L 248 196" stroke="{GOLD}" stroke-width="3" marker-end="url(#arrow)"/>

  <ellipse cx="430" cy="248" rx="150" ry="40" fill="#e7d7b8" stroke="{INK}" stroke-width="1.6"/>
  <ellipse cx="430" cy="234" rx="150" ry="40" fill="#f0e2c4" stroke="{INK}" stroke-width="1.6"/>
  <ellipse cx="430" cy="234" rx="78" ry="18" fill="#c9b48a" stroke="{SLATE}" stroke-width="1.2"/>
  <path d="M 392 168 L 404 226 L 456 226 L 468 168 Z" fill="#c46b2c" stroke="{INK}" stroke-width="1.4"/>
  <ellipse cx="430" cy="168" rx="40" ry="10" fill="#a85722" stroke="{INK}" stroke-width="1.2"/>
  <path d="M 430 168 C 430 130, 400 118, 392 96" fill="none" stroke="{GREEN}" stroke-width="3"/>
  <path d="M 430 150 C 450 128, 478 126, 492 108" fill="none" stroke="{GREEN}" stroke-width="3"/>
  <ellipse cx="388" cy="92" rx="16" ry="9" fill="{GREEN_LT}" stroke="{GREEN}"/>
  <ellipse cx="496" cy="104" rx="16" ry="9" fill="{GREEN_LT}" stroke="{GREEN}"/>
  <ellipse cx="430" cy="86" rx="14" ry="10" fill="{GREEN_LT}" stroke="{GREEN}"/>
  <text class="lb" x="372" y="318">Lazy susan + pot</text>
  <text class="xs" x="368" y="336">Design load 3 kg</text>

  <circle cx="598" cy="234" r="22" fill="#333" stroke="{INK}"/>
  <circle cx="598" cy="234" r="10" fill="#888"/>
  <rect x="628" y="212" width="78" height="44" rx="6" fill="{BLUE_LT}" stroke="{BLUE}" stroke-width="1.6"/>
  <text class="xs" x="638" y="238">28BYJ-48</text>
  <text class="lb" x="590" y="318">Friction drive</text>
  <text class="xs" x="578" y="336">Pulley + O-ring tire</text>

  {box(740, 110, 200, 190, CARD)}
  <text class="lb" x="756" y="136">Off-platter electronics</text>
  <text class="l" x="756" y="162">FireBeetle 2 ESP32-E</text>
  <text class="l" x="756" y="184">2x 18650 + 5 V boost</text>
  <text class="l" x="756" y="206">ULN2003 driver</text>
  <text class="l" x="756" y="228">A3144 hall + magnet</text>
  <text class="xs" x="756" y="258">Mounted higher than</text>
  <text class="xs" x="756" y="274">the drip tray</text>
'''
    write("hero-overview.svg", svg(970, 360, body, "Plant rotator overview"))


def block():
    body = DEFS + f'''
  <text class="h" x="32" y="40">System block diagram</text>
  <text class="s" x="32" y="62">Power, control, sense, and mechanics. Arrows show energy or information flow.</text>

  {box(40, 100, 180, 72, ORANGE_LT, ORANGE)}
  <text class="lb" x="58" y="130">2x 18650 parallel</text>
  <text class="xs" x="70" y="150">~6000 mAh pack</text>

  {box(280, 100, 180, 72, BLUE_LT, BLUE)}
  <text class="lb" x="292" y="130">FireBeetle 2 ESP32-E</text>
  <text class="xs" x="318" y="150">Wi-Fi, NTP, GPIO</text>

  {box(520, 100, 170, 72, BLUE_LT, BLUE)}
  <text class="lb" x="548" y="130">ULN2003 board</text>
  <text class="xs" x="548" y="150">Sinks coil current</text>

  {box(750, 100, 170, 72, GREEN_LT, GREEN)}
  <text class="lb" x="772" y="130">28BYJ-48 motor</text>
  <text class="xs" x="772" y="150">5 V geared stepper</text>

  {box(40, 250, 180, 72, ORANGE_LT, ORANGE)}
  <text class="lb" x="78" y="280">Home Wi-Fi</text>
  <text class="xs" x="78" y="300">NTP time of day</text>

  {box(280, 250, 180, 72, CARD, SLATE)}
  <text class="lb" x="304" y="280">A3144 hall switch</text>
  <text class="xs" x="308" y="300">Home magnet detect</text>

  {box(520, 250, 170, 72, CARD, SLATE)}
  <text class="lb" x="548" y="280">Drive wheel</text>
  <text class="xs" x="542" y="300">GT2 20T + O-ring</text>

  {box(750, 250, 170, 72, GREEN_LT, GREEN)}
  <text class="lb" x="772" y="280">Lazy susan rim</text>
  <text class="xs" x="772" y="300">Pot + plant, 3 kg</text>

  <path d="M 220 136 L 278 136" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <text class="xs" x="228" y="128">VBAT</text>
  <path d="M 460 136 L 518 136" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <text class="xs" x="468" y="128">IN1–IN4</text>
  <path d="M 690 136 L 748 136" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <text class="xs" x="704" y="128">coils</text>

  <path d="M 130 250 L 130 220 L 300 220 L 300 174" stroke="{INK}" stroke-width="2" fill="none" marker-end="url(#arrow)"/>
  <text class="xs" x="168" y="242">NTP</text>

  <path d="M 370 250 L 370 174" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <text class="xs" x="378" y="220">home pulse</text>

  <path d="M 835 172 L 835 248" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <text class="xs" x="842" y="214">shaft</text>
  <path d="M 750 286 L 692 286" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <text class="xs" x="700" y="278">friction</text>

  <text class="s" x="40" y="350">Battery feeds the FireBeetle directly. A switched 5 V boost feeds the ULN2003 and A3144 only while moving.</text>
'''
    write("system-block-diagram.svg", svg(960, 370, body, "System block diagram"))


def wiring():
    body = DEFS + f'''
  <text class="h" x="28" y="38">Wiring diagram</text>
  <text class="s" x="28" y="60">FireBeetle 2 ESP32-E, switched 5 V boost, ULN2003, 28BYJ-48, A3144. Common ground. Hall pulled up to 3.3 V.</text>

  {box(28, 84, 250, 500, BLUE_LT, BLUE, 12)}
  <text class="lb" x="48" y="112">FireBeetle 2 ESP32-E</text>
  <text class="xs" x="48" y="130">DFR0654, ESP32-WROOM-32E</text>
  <text class="pin" x="48" y="168">PH2.0         battery in</text>
  <text class="pin" x="48" y="192">GND           ground</text>
  <text class="pin" x="48" y="216">3V3           3.3 V out</text>
  <text class="pin" x="48" y="256">GPIO25        IN1</text>
  <text class="pin" x="48" y="280">GPIO26        IN2</text>
  <text class="pin" x="48" y="304">GPIO16        IN3</text>
  <text class="pin" x="48" y="328">GPIO17        IN4</text>
  <text class="pin" x="48" y="368">GPIO4         HALL</text>
  <text class="xs" x="48" y="392">pinMode INPUT_PULLUP</text>
  <text class="pin" x="48" y="424">GPIO13        BOOST EN</text>
  <text class="pin" x="48" y="448">GPIO34        VBAT sense</text>
  <text class="pin" x="48" y="480">GPIO21        SDA (v1)</text>
  <text class="pin" x="48" y="504">GPIO22        SCL (v1)</text>
  <text class="xs" x="48" y="540">USB-C charges the pack</text>
  <text class="xs" x="48" y="558">GPIO27 is the user button</text>

  {box(360, 84, 250, 250, CARD, SLATE, 12)}
  <text class="lb" x="380" y="112">ULN2003 driver</text>
  <text class="pin" x="380" y="148">IN1   from GPIO25</text>
  <text class="pin" x="380" y="172">IN2   from GPIO26</text>
  <text class="pin" x="380" y="196">IN3   from GPIO16</text>
  <text class="pin" x="380" y="220">IN4   from GPIO17</text>
  <text class="pin" x="380" y="252">+     from 5 V rail</text>
  <text class="pin" x="380" y="276">-     from GND rail</text>
  <text class="xs" x="380" y="308">Keyed 5-pin motor socket</text>

  {box(690, 84, 250, 170, GREEN_LT, GREEN, 12)}
  <text class="lb" x="710" y="112">28BYJ-48</text>
  <text class="l" x="710" y="140">5-wire unipolar stepper</text>
  <text class="l" x="710" y="162">Red = +5 V common</text>
  <text class="l" x="710" y="184">Blue, pink, yellow, orange</text>
  <text class="xs" x="710" y="214">Do not power from 3V3</text>
  <text class="xs" x="710" y="232">About 200–250 mA while stepping</text>

  {box(360, 360, 250, 194, ORANGE_LT, ORANGE, 12)}
  <text class="lb" x="380" y="388">A3144 hall switch</text>
  <text class="pin" x="380" y="416">1 VCC   from 5 V</text>
  <text class="pin" x="380" y="440">2 GND   from GND</text>
  <text class="pin" x="380" y="464">3 OUT   to GPIO4</text>
  <text class="xs" x="380" y="492">Open collector, needs pull-up</text>
  <text class="xs" x="380" y="510">Datasheet VCC min is 4.5 V</text>
  <text class="xs" x="380" y="528">South pole faces the marked side</text>

  {box(690, 280, 250, 130, ORANGE_LT, ORANGE, 12)}
  <text class="lb" x="710" y="308">Battery + 5 V boost</text>
  <text class="l" x="710" y="336">Pack to FireBeetle PH2.0</text>
  <text class="l" x="710" y="358">Boost 5 V to ULN2003 +</text>
  <text class="l" x="710" y="380">Boost 5 V to A3144 VCC</text>
  <text class="l" x="710" y="402">GPIO13 enables the boost</text>

  {box(690, 430, 250, 124, CARD, SLATE, 12)}
  <text class="lb" x="710" y="458">Pull-up options</text>
  <text class="l" x="710" y="484">ESP32 internal pull-up, or</text>
  <text class="l" x="710" y="506">10 kOhm from OUT to 3V3</text>
  <text class="xs" x="710" y="530">Never pull the ESP32 pin to 5 V</text>

  <path d="M 278 256 L 358 148" stroke="{BLUE}" stroke-width="2" fill="none"/>
  <path d="M 278 280 L 358 172" stroke="{BLUE}" stroke-width="2" fill="none"/>
  <path d="M 278 304 L 358 196" stroke="{BLUE}" stroke-width="2" fill="none"/>
  <path d="M 278 328 L 358 220" stroke="{BLUE}" stroke-width="2" fill="none"/>
  <path d="M 610 160 L 688 150" stroke="{GREEN}" stroke-width="2" fill="none"/>
  <path d="M 278 368 L 358 464" stroke="{ORANGE}" stroke-width="2" fill="none"/>
'''
    write("wiring-diagram.svg", svg(970, 610, body, "Wiring diagram"))


def mechanical():
    body = DEFS + f'''
  <text class="h" x="28" y="38">Mechanical side view</text>
  <text class="s" x="28" y="60">Motor stays off the platter. A spring or rubber band keeps the O-ring tire pressed to the rim.</text>

  <rect x="40" y="470" width="900" height="18" fill="#cbb892" stroke="{INK}"/>
  <text class="xs" x="48" y="510">Windowsill / table</text>

  <ellipse cx="400" cy="456" rx="230" ry="16" fill="#d9e4ea" stroke="{BLUE}" stroke-width="1.4"/>
  <text class="xs" x="348" y="460">8 in drip saucer</text>

  <rect x="230" y="428" width="340" height="16" rx="3" fill="#b9a078" stroke="{INK}"/>
  <rect x="210" y="384" width="380" height="28" rx="4" fill="#e6d3a8" stroke="{INK}" stroke-width="1.6"/>
  <text class="lb" x="330" y="404">Lazy susan platter, 10–12 in</text>

  <path d="M 340 270 L 358 384 L 442 384 L 460 270 Z" fill="#c46b2c" stroke="{INK}" stroke-width="1.5"/>
  <ellipse cx="400" cy="270" rx="62" ry="14" fill="#a85722" stroke="{INK}"/>
  <text class="xs" x="352" y="330">Pot base ~6.5 in</text>
  <path d="M 400 270 C 400 220, 360 200, 348 170" fill="none" stroke="{GREEN}" stroke-width="3"/>
  <path d="M 400 250 C 430 210, 470 208, 488 176" fill="none" stroke="{GREEN}" stroke-width="3"/>
  <ellipse cx="342" cy="164" rx="18" ry="10" fill="{GREEN_LT}" stroke="{GREEN}"/>
  <ellipse cx="494" cy="170" rx="18" ry="10" fill="{GREEN_LT}" stroke="{GREEN}"/>
  <ellipse cx="402" cy="152" rx="16" ry="12" fill="{GREEN_LT}" stroke="{GREEN}"/>

  <rect x="548" y="392" width="18" height="10" fill="#333" stroke="{INK}"/>
  <text class="xs" x="478" y="372">Magnet under rim</text>

  <rect x="548" y="438" width="32" height="16" rx="2" fill="{ORANGE_LT}" stroke="{ORANGE}"/>
  <text class="xs" x="500" y="468">A3144 on frame</text>

  <circle cx="628" cy="398" r="30" fill="#2b2b2b" stroke="{INK}" stroke-width="1.6"/>
  <circle cx="628" cy="398" r="16" fill="#9aa3ad" stroke="{INK}"/>
  <circle cx="628" cy="398" r="5" fill="#444"/>
  <text class="xs" x="600" y="352">O-ring tire</text>

  <rect x="668" y="372" width="86" height="54" rx="6" fill="{BLUE_LT}" stroke="{BLUE}" stroke-width="1.6"/>
  <text class="xs" x="682" y="404">28BYJ-48</text>

  <rect x="656" y="428" width="170" height="42" fill="#c4a574" stroke="{INK}"/>
  <text class="xs" x="688" y="454">Wood block mount</text>

  <path d="M 754 372 C 776 352, 798 384, 820 364 C 842 344, 864 376, 886 356" fill="none" stroke="{RED}" stroke-width="2.4"/>
  <text class="xs" x="780" y="340">Spring / rubber band preload</text>

  {box(760, 140, 170, 120, CARD, SLATE)}
  <text class="lb" x="776" y="166">FireBeetle + pack</text>
  <text class="xs" x="776" y="190">Outside platter edge</text>
  <text class="xs" x="776" y="208">Above the saucer rim</text>
  <text class="xs" x="776" y="226">Boost, driver, breadboard</text>
  <line x1="845" y1="260" x2="845" y2="428" stroke="{SLATE}" stroke-width="2"/>
'''
    write("mechanical-side-view.svg", svg(970, 530, body, "Mechanical side view"))


def state_machine():
    body = DEFS + f'''
  <text class="h" x="28" y="38">Firmware state machine</text>
  <text class="s" x="28" y="60">Wake, decide, act, sleep. Coils stay off except during MOVE and HOME_SEEK.</text>

  {box(40, 110, 150, 70, BLUE_LT, BLUE)}
  <text class="lb" x="82" y="140">BOOT</text>
  <text class="xs" x="58" y="160">restore RTC state</text>

  {box(250, 110, 170, 70, BLUE_LT, BLUE)}
  <text class="lb" x="278" y="140">SYNC_TIME</text>
  <text class="xs" x="272" y="160">Wi-Fi + NTP if stale</text>

  {box(480, 110, 170, 70, ORANGE_LT, ORANGE)}
  <text class="lb" x="516" y="140">HOME_SEEK</text>
  <text class="xs" x="500" y="160">creep until hall trips</text>

  {box(710, 110, 160, 70, GREEN_LT, GREEN)}
  <text class="lb" x="748" y="140">DECIDE</text>
  <text class="xs" x="728" y="160">daylight? turn due?</text>

  {box(710, 250, 160, 70, GREEN_LT, GREEN)}
  <text class="lb" x="756" y="280">MOVE</text>
  <text class="xs" x="728" y="300">step 90 deg, coils off</text>

  {box(480, 250, 170, 70, CARD, SLATE)}
  <text class="lb" x="530" y="280">SLEEP</text>
  <text class="xs" x="498" y="300">deep sleep to next slot</text>

  {box(250, 250, 170, 70, CARD, SLATE)}
  <text class="lb" x="300" y="280">IDLE</text>
  <text class="xs" x="268" y="300">night, or turn not due</text>

  {box(40, 250, 150, 70, ORANGE_LT, ORANGE)}
  <text class="lb" x="82" y="280">FAULT</text>
  <text class="xs" x="54" y="300">log, coils off, retry</text>

  <path d="M 190 145 L 248 145" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <path d="M 420 145 L 478 145" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <path d="M 650 145 L 708 145" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <path d="M 790 180 L 790 248" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <text class="xs" x="798" y="220">turn due</text>
  <path d="M 710 285 L 652 285" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <path d="M 480 285 L 422 285" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <path d="M 250 285 L 200 285 L 200 360 L 565 360 L 565 322" stroke="{INK}" stroke-width="2" fill="none" marker-end="url(#arrow)"/>
  <path d="M 115 180 L 115 248" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <text class="xs" x="122" y="220">error</text>
  <path d="M 115 320 L 115 360 L 200 360" stroke="{INK}" stroke-width="2" fill="none"/>
  <path d="M 565 250 L 565 200 L 335 200 L 335 182" stroke="{INK}" stroke-width="2" fill="none" marker-end="url(#arrow)"/>
  <text class="xs" x="400" y="194">timer wake</text>

  <text class="s" x="40" y="400">If DECIDE finds no turn due, firmware goes to IDLE, then SLEEP. FAULT never spins unbounded.</text>
  <text class="s" x="40" y="422">HOME_SEEK has a step budget of a bit more than one platter turn. RTC memory keeps state across sleep.</text>
'''
    write("firmware-state-machine.svg", svg(910, 450, body, "Firmware state machine"))


def timeline():
    # 70..860 maps 00:00..24:00 → 32.9167 px/hour
    def x_at(hour):
        return 70 + hour * (790 / 24)

    events = [
        (7.5, ORANGE, "home", -28),
        (8.0, GREEN, "", 42),
        (10.0, GREEN, "", 42),
        (12.0, GREEN, "", 42),
        (14.0, GREEN, "", 42),
        (16.0, GREEN, "", 42),
        (18.0, GREEN, "", 42),
    ]
    marks = []
    for hour, color, label, dy in events:
        x = x_at(hour)
        marks.append(f'<circle cx="{x:.1f}" cy="170" r="7" fill="{color}"/>')
        if label:
            marks.append(f'<text class="xs" x="{x - 16:.1f}" y="{170 + dy}">{label}</text>')

    ticks = []
    for hour, label in [(0, "00:00"), (6, "06:00"), (12, "12:00"), (18, "18:00"), (24, "24:00")]:
        x = x_at(hour)
        ticks.append(f'<line x1="{x:.1f}" y1="160" x2="{x:.1f}" y2="180" stroke="{INK}" stroke-width="1.4"/>')
        ticks.append(f'<text class="xs" x="{x - 16:.1f}" y="214">{label}</text>')

    day_x = x_at(7.5)
    day_w = x_at(18) - day_x
    night2_x = x_at(18)
    night2_w = x_at(24) - night2_x

    body = DEFS + f'''
  <text class="h" x="28" y="38">Daily timeline</text>
  <text class="s" x="28" y="60">Example civil day. Turns only in the daylight window. One home seek. Night is deep sleep.</text>

  <rect x="70" y="120" width="{day_x - 70:.1f}" height="50" fill="#d9dde3"/>
  <rect x="{day_x:.1f}" y="120" width="{day_w:.1f}" height="50" fill="#f3e3b0"/>
  <rect x="{night2_x:.1f}" y="120" width="{night2_w:.1f}" height="50" fill="#d9dde3"/>
  <text class="xs" x="140" y="150">night sleep</text>
  <text class="lb" x="430" y="150">daylight window</text>
  <text class="xs" x="730" y="150">night sleep</text>
  <line x1="70" y1="170" x2="860" y2="170" stroke="{INK}" stroke-width="2"/>
  {''.join(ticks)}
  {''.join(marks)}

  {box(70, 250, 240, 90, GREEN_LT, GREEN)}
  <text class="lb" x="88" y="278">Green: 90 deg turn</text>
  <text class="l" x="88" y="302">About 60 s at 4 RPM</text>
  <text class="l" x="88" y="322">Then coils off, deep sleep</text>

  {box(330, 250, 250, 90, ORANGE_LT, ORANGE)}
  <text class="lb" x="348" y="278">Orange: daily re-home</text>
  <text class="l" x="348" y="302">Creep until magnet trips hall</text>
  <text class="l" x="348" y="322">Cancels friction-drive slip</text>

  {box(600, 250, 250, 90, CARD, SLATE)}
  <text class="lb" x="618" y="278">Grey: no motion</text>
  <text class="l" x="618" y="302">Plant stays put overnight</text>
  <text class="l" x="618" y="322">Wake only for the next slot</text>

  <text class="s" x="70" y="372">Window hours are config, not astronomy, in v0. v1 can use a BH1750 so a dark afternoon skips the turn.</text>
'''
    write("daily-timeline.svg", svg(900, 400, body, "Daily timeline of turns"))


def torque():
    body = DEFS + f'''
  <text class="h" x="28" y="38">Gear ratio and torque at the platter</text>
  <text class="s" x="28" y="60">A small wheel on a large rim multiplies torque and divides speed. Slip is the tax.</text>

  <circle cx="230" cy="240" r="150" fill="#f0e2c4" stroke="{INK}" stroke-width="2"/>
  <circle cx="230" cy="240" r="18" fill="#c9b48a" stroke="{INK}"/>
  <text class="lb" x="198" y="246">platter</text>
  <text class="xs" x="156" y="412">D_p = 254-305 mm (10-12 in)</text>

  <circle cx="412" cy="240" r="28" fill="#2b2b2b" stroke="{INK}" stroke-width="2"/>
  <circle cx="412" cy="240" r="12" fill="#9aa3ad"/>
  <text class="xs" x="392" y="286">wheel</text>
  <text class="xs" x="368" y="304">D_w = 16-18 mm</text>

  {box(500, 110, 360, 270, CARD, SLATE)}
  <text class="lb" x="520" y="142">Working numbers</text>
  <text class="l" x="520" y="174">ratio = D_p / D_w</text>
  <text class="l" x="520" y="198">11 in platter, 17.5 mm tire</text>
  <text class="l" x="520" y="222">ratio = 279 / 17.5 = 16.0</text>
  <text class="l" x="520" y="254">T_motor = 0.03 N m</text>
  <text class="l" x="520" y="278">T_platter = 0.03 x 16 = 0.48 N m</text>
  <text class="l" x="520" y="302">ideal, before slip and drag</text>
  <text class="l" x="520" y="338">Measure D_w after fitting the O-ring.</text>
  <text class="xs" x="520" y="360">Bare GT2 20T tooth OD is 12.2 mm.</text>
'''
    write("torque-ratio.svg", svg(890, 430, body, "Torque and ratio diagram"))


def power():
    body = DEFS + f'''
  <text class="h" x="28" y="38">Battery power path</text>
  <text class="s" x="28" y="60">The pack feeds the FireBeetle all the time. The 5 V boost runs only while the motor or hall sensor is needed.</text>

  {box(40, 110, 200, 90, ORANGE_LT, ORANGE)}
  <text class="lb" x="62" y="146">2x 18650 parallel</text>
  <text class="l" x="62" y="170">3.0-4.2 V, ~6000 mAh</text>

  {box(320, 110, 220, 90, BLUE_LT, BLUE)}
  <text class="lb" x="348" y="146">FireBeetle 2 ESP32-E</text>
  <text class="l" x="348" y="170">Sleep ~13 uA after pad cut</text>

  {box(620, 110, 220, 90, CARD, SLATE)}
  <text class="lb" x="668" y="146">USB-C charge</text>
  <text class="l" x="652" y="170">Onboard charger, 500 mA</text>

  {box(40, 260, 200, 90, ORANGE_LT, ORANGE)}
  <text class="lb" x="78" y="296">5 V boost</text>
  <text class="l" x="62" y="320">EN from GPIO13</text>

  {box(320, 260, 220, 90, GREEN_LT, GREEN)}
  <text class="lb" x="360" y="296">ULN2003 + motor</text>
  <text class="l" x="360" y="320">~240 mA while stepping</text>

  {box(620, 260, 220, 90, CARD, SLATE)}
  <text class="lb" x="668" y="296">A3144 hall</text>
  <text class="l" x="668" y="320">~5 mA, only when homing</text>

  <path d="M 240 155 L 318 155" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <path d="M 540 155 L 618 155" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <path d="M 140 200 L 140 258" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <path d="M 240 305 L 318 305" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <path d="M 540 305 L 618 305" stroke="{INK}" stroke-width="2" marker-end="url(#arrow)"/>
  <path d="M 430 200 L 430 230 L 140 230 L 140 258" stroke="{BLUE}" stroke-width="2" fill="none"/>
  <text class="xs" x="250" y="224">GPIO13 enable, pulled down in sleep</text>

  <text class="s" x="40" y="390">Planning budget: about 60 mAh/day from the pack. 80% of 6000 mAh lasts about 80 days.</text>
'''
    write("power-path.svg", svg(880, 420, body, "Battery power path"))


if __name__ == "__main__":
    hero()
    block()
    wiring()
    mechanical()
    state_machine()
    timeline()
    torque()
    power()
