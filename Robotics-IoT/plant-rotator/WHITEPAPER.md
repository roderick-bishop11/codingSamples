# ESP32 plant rotator — v0 whitepaper

Status: design only. No firmware project in this folder yet.

![Plant rotator overview](images/hero-overview.png)

A lazy susan carries a houseplant. An ESP32 turns the platter a quarter turn every couple of daylight hours so each side of the plant sees the window. A hall sensor finds home once a day and cancels slip from the friction drive.

Hardware sections assume no prior electronics. Software sections assume you already write services and state machines.

---

## 1. Problem

A plant on a sill grows toward the window. The near side gets more light, the far side less. Manual turning works until it is forgotten.

This machine turns the pot slowly and on a clock. It does not try to track the sun. It only needs to present a new face of the plant to the same window.

---

## 2. Requirements

| ID | Requirement |
| --- | --- |
| R1 | Rotate a houseplant so all sides get window light over a day. |
| R2 | Carry the current pot: base about 6.5 in, plant + pot about 1.28 kg now. |
| R3 | Design load 3 kg. Watering grows toward about 500 ml a week within a year. Same pot kept about 2 years. |
| R4 | Platter is a thrifted lazy susan, about 10 to 12 in. |
| R5 | Drive is a 28BYJ-48 5 V geared stepper, ULN2003 board, friction wheel on the rim. |
| R6 | Controller is an ESP32-WROOM-32 DevKit already on hand. |
| R7 | Find a repeatable home with a hall sensor and a magnet. Re-home once a day. |
| R8 | Power from a 5 V USB wall adapter. |
| R9 | Get time from Wi-Fi / NTP. Turn 90° every couple of hours in daylight only. |
| R10 | De-energize stepper coils between moves. Deep sleep between moves. |
| R11 | Keep water off the electronics: drip tray under the pot; boards outside the platter and above the tray. |
| R12 | v0 is a documented plan. Firmware comes later. |

Optional later: BH1750 light sensor, a small web page, Home Assistant.

Water and load, worked:

- 500 ml of water is 0.50 kg if it all stays in the pot. Soil never holds a full week of water at once, but the design still treats +0.5 kg as a real bump.
- 1.28 kg + 0.50 kg = 1.78 kg before plant growth.
- 3 kg leaves margin for a wetter pot, a heavier cachepot, and two years of growth.

---

## 3. Architecture

![System block diagram](images/system-block-diagram.png)

Five pieces:

1. **Mechanics.** Lazy susan, pot, friction wheel, wood-block motor mount.
2. **Actuation.** 28BYJ-48 + ULN2003.
3. **Sensing.** A3144 hall switch + magnet. Optional BH1750 later.
4. **Control.** ESP32: time, schedule, step pulses, sleep.
5. **Power.** 5 V USB adapter, common ground.

The motor never sits on the platter. The wheel presses the rim. The platter is a large driven gear with no teeth.

---

## 4. Hardware walkthrough

Audience: college freshman. Goal: name the parts and why each one is there.

### 4.1 Voltage, current, ground

- **Voltage** is electrical pressure. USB and this motor want 5 V. ESP32 GPIO pins speak 3.3 V.
- **Current** is flow. The motor draws a few hundred milliamps while stepping. An ESP32 pin can source only tens of milliamps, and only at 3.3 V.
- **Ground (GND)** is the shared 0 V reference. Every board in this project must share GND. A signal is a voltage *between* a pin and GND. Two boards with separate grounds cannot agree on what "high" means.

The ESP32 GPIO pins are **not 5 V tolerant**. A 5 V signal into a GPIO can damage the chip. That is why the hall output is pulled up to 3.3 V, not 5 V.

### 4.2 What a stepper is

A DC motor spins while power is applied. A **stepper** moves in fixed angular clicks. Pulse the coils in order and the shaft advances one step. Count pulses and you know how far you asked it to go. You do not automatically know how far the *platter* went: friction drive can slip. Homing exists because of that.

The 28BYJ-48 is a small 5 V unipolar stepper with a gearbox. The can is 28 mm. The shaft is 5 mm with a flat (a D-shaft). Datasheet gearing is 1/64. In half-step mode the output shaft takes 4096 steps per turn. Useful speed is slow: about 10–15 RPM before it starts missing steps.

![28BYJ-48 stepper and ULN2003 driver](images/photo-28byj48-uln2003.jpg)

*Photo: Kushagra Keshari, [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), via [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:28BYJ-48_unipolar_stepper_motor_with_ULN2003_driver.jpg). Resized.*

Holding / pull-in torque is on the order of 0.03 N·m at the motor shaft. That is enough to lift about 300 g on a 1 cm arm. The platter is a much larger arm, which is why the rim drive matters. See §6.

### 4.3 What the driver board does

Each motor coil is about 50 Ω. At 5 V that is about 100 mA per coil, and two coils are often on together. An ESP32 GPIO cannot supply that current, and it cannot supply 5 V.

The **ULN2003** is a Darlington transistor array. The ESP32 only has to present a 3.3 V "on" signal to IN1–IN4. Each ULN2003 channel then connects one coil to GND and lets the 5 V rail push current through the coil. The chip also includes diodes that catch the voltage spike when a coil turns off.

ULN2003 inputs switch at about 2.4 V, so 3.3 V GPIO is enough. No level shifter on the step lines.

If IN1–IN4 are wired in the order printed on some tutorials, the Arduino `Stepper` library wants the constructor order `IN1, IN3, IN2, IN4`. Wrong order: the motor buzzes and does not turn.

### 4.4 Why the ESP32 cannot drive the motor directly

Three mismatches:

| | ESP32 GPIO | 28BYJ-48 coil |
| --- | --- | --- |
| Voltage | 3.3 V | 5 V |
| Current | ~12–40 mA recommended | ~100 mA per coil |
| Inductive spike | GPIO has no clamp for a motor coil | Coil dumps a spike when switched |

The driver board is the adapter between those two worlds.

### 4.5 What a hall sensor is

A **hall-effect sensor** outputs a signal when a magnetic field is present. The A3144 is a digital hall *switch*: output stays high until a strong enough **south** pole faces the marked side, then the output goes low.

It is **open collector**. The chip can pull the output down to GND. It cannot drive the output high. A **pull-up resistor** holds the line high when no magnet is present. The ESP32 internal pull-up does this. A 10 kΩ resistor from OUT to 3.3 V is the discrete equivalent.

Datasheet supply is **4.5 V to 24 V**. Power the A3144 from 5 V. Pull the output up to 3.3 V so the ESP32 pin never sees 5 V.

Pinout, marked face toward you, legs down: 1 VCC, 2 GND, 3 OUT. If the sensor "does nothing," flip the magnet.

### 4.6 Controller

![ESP32-WROOM-32 DevKit](images/photo-esp32-devkit.jpg)

*Photo: Ubahnverleih, [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/), via [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:ESP32_Espressif_ESP-WROOM-32_Dev_Board.jpg). Resized.*

The ESP32-WROOM-32 DevKit runs the schedule, talks Wi-Fi for NTP, pulses the driver, reads the hall pin, and deep-sleeps. USB on the DevKit is for flashing and serial logs. Field power still comes from the 5 V adapter into VIN / 5V.

### 4.7 Power

One 5 V 2 A USB adapter feeds:

- ESP32 VIN
- ULN2003 `+`
- A3144 VCC

2 A is plenty. Peak draw during a move is under 0.5 A. Share GND. Do not power the motor from the ESP32 `3V3` pin.

---

## 5. Wiring and pins

![Wiring diagram](images/wiring-diagram.png)

### 5.1 Pin choice

Avoid:

- **GPIO6–11**: SPI flash. Using them bricks the boot.
- **GPIO34, 35, 36, 39**: input only, and **no internal pull-up**. A hall on these pins needs an external 10 kΩ.
- **GPIO0, 2, 5, 12, 15**: strapping pins sampled at reset. A driver input or a sensor that holds the wrong level can stop boot. GPIO12 high at boot is a classic "board will not start."
- **GPIO1 / GPIO3**: USB serial. Leave them for logs.
- **GPIO16 / 17**: free on WROOM-32, used for PSRAM on some WROVER boards. Skip them so the pin map stays portable.

Chosen pins, all safe on a common 30-pin WROOM-32 DevKit:

| Function | GPIO | Why |
| --- | --- | --- |
| ULN2003 IN1 | 25 | Output, not strapping, not flash |
| ULN2003 IN2 | 26 | Same |
| ULN2003 IN3 | 32 | Same |
| ULN2003 IN4 | 33 | Same |
| A3144 OUT | 27 | Input with internal pull-up, interrupt-capable |
| BH1750 SDA (v1) | 21 | Default I2C on many ESP32 cores |
| BH1750 SCL (v1) | 22 | Default I2C |

GPIO14 is avoided for coils: some cores pulse it during boot and the motor can twitch.

### 5.2 Connection table

| From | To | Notes |
| --- | --- | --- |
| Adapter 5 V | ESP32 VIN, ULN2003 +, A3144 pin 1 | Common 5 V rail |
| Adapter GND | ESP32 GND, ULN2003 −, A3144 pin 2 | Common ground |
| GPIO25 | ULN2003 IN1 | 3.3 V logic |
| GPIO26 | ULN2003 IN2 | |
| GPIO32 | ULN2003 IN3 | |
| GPIO33 | ULN2003 IN4 | |
| GPIO27 | A3144 pin 3 | `INPUT_PULLUP`, or 10 kΩ to 3V3 |
| ESP32 3V3 | pull-up rail only | Never to A3144 VCC |
| ULN2003 socket | 28BYJ-48 plug | Keyed; red is +5 V common |

Hall idle reads HIGH. Magnet present reads LOW.

---

## 6. Mechanics and torque

![Mechanical side view](images/mechanical-side-view.png)

![Torque and ratio](images/torque-ratio.png)

### 6.1 Friction drive

A rubber wheel on the motor shaft presses the lazy-susan rim. Motor turns, rim turns. No gear teeth to print. The cost is slip, which is why home exists.

The motor is mounted on a wood block beside the platter, screwed to the base board. A spring or rubber band pulls the block toward the rim so the tire stays loaded as the O-ring wears.

### 6.2 The wheel

Off-the-shelf rubber wheels for a 5 mm D-shaft are hard to find. v0 wheel:

- GT2 20-tooth timing pulley, 5 mm bore
- Set screw on the shaft flat
- Rubber O-ring stretched on as a tire

A 3D-printed hub with a molded or glued tire is the alternative if the O-ring walks off or the tooth profile chews the rubber.

Pulley geometry that listings mix up:

| Feature | Size |
| --- | --- |
| Pitch diameter | 20 × 2 mm / π = 12.73 mm |
| Tooth outside diameter | about 12.22 mm |
| Flange outside diameter | about 16–17 mm |

The "12 to 16 mm" figure is the bare pulley, depending on whether you measure teeth or flanges. The tire is larger than the metal.

O-ring kit on hand: 12×3, 13×3, 14×2.5, 16×2 mm. Start with **12×3**. Inner diameter 12 mm stretches slightly onto the 12.22 mm tooth OD. A 16×2 ring matches the flange, not the teeth, and will sit loose.

Planning diameter after the tire is fitted: **about 17.5 mm**. Measure with calipers. Firmware uses the measured number.

### 6.3 Ratio math

Rim-to-wheel ratio:

```
ratio = D_platter / D_wheel
```

| Platter | Wheel 12.2 mm (bare teeth) | Wheel 16 mm (flange) | Wheel 17.5 mm (12×3 tire) |
| --- | --- | --- | --- |
| 10 in = 254 mm | 20.8 | 15.9 | 14.5 |
| 11 in = 279 mm | 22.9 | 17.5 | 16.0 |
| 12 in = 305 mm | 25.0 | 19.1 | 17.4 |

The old "about 12" ratio assumed a larger wheel. With this pulley and tire the ratio is about **15 to 17**, not 12.

One motor turn moves the platter by `1 / ratio` turns. For an 11 in platter and 17.5 mm tire:

```
platter turn per motor turn = 17.5 / 279 ≈ 0.063 turn ≈ 22.6°
```

A 90° platter move is `0.25 × 16.0 = 4.0` motor turns.

Half-steps for that move:

```
steps = 0.25 * ratio * 4096
      = 0.25 * 16.0 * 4096
      = 16384 half-steps
```

At 600 half-steps/s the move takes about 27 s. Use a slower rate on the first bring-up.

### 6.4 Torque

Torque is force times radius. The motor makes about **0.03 N·m** at its shaft.

Force at the tire contact:

```
F = T_motor / r_wheel
  = 0.03 / 0.00875
  ≈ 3.4 N
```

That same force acts on the platter rim, so platter torque is multiplied by the radius ratio:

```
T_platter = T_motor * (D_platter / D_wheel)
          = 0.03 * 16
          ≈ 0.48 N·m
```

Ideal, before slip. Real delivered torque is lower: O-ring slip, lazy-susan drag, and the ULN2003 voltage drop.

The 3 kg load does **not** appear as 3 kg of drive force. Weight sits on the bearing. The motor only has to overcome bearing friction and start the inertia. A healthy lazy susan should need well under 0.48 N·m. If the platter is stiff, clean or replace the bearing before raising preload.

Preload: rubber on a plastic or wood rim, take µ ≈ 0.5. To pass 3.4 N of tangent force you need about `3.4 / 0.5 ≈ 7 N` of normal force, roughly 0.7 kgf. The spring or rubber band supplies that. Too little: slip. Too much: the lazy susan bearing binds and the motor stalls.

---

## 7. Firmware design

Audience: young professional. v0 describes the firmware. It does not ship it.

### 7.1 Structure

Keep hardware details behind small modules. Same instinct as a service with adapters.

```
plant-rotator/firmware/          # later, not in v0
  platformio.ini or sketch
  src/main.cpp                   # setup/loop or app_main, state machine only
  src/config.h                   # pins, diameters, daylight window, TZ
  src/stepper.*                  # half-step sequence, coil release
  src/home.*                     # hall seek, timeout
  src/schedule.*                 # next wake, daylight test
  src/net_time.*                 # Wi-Fi join, NTP, last sync
  src/store.*                    # RTC RAM + NVS
```

`main` owns the state machine. Modules do not sleep the chip or join Wi-Fi on their own.

Illustrative pin and step constants:

```cpp
static const int PIN_IN1 = 25;
static const int PIN_IN2 = 26;
static const int PIN_IN3 = 32;
static const int PIN_IN4 = 33;
static const int PIN_HALL = 27;

static const int HALFSTEPS_PER_MOTOR_REV = 4096;
static const float PLATTER_DIAMETER_MM = 279.0f;  // measure yours
static const float WHEEL_DIAMETER_MM = 17.5f;     // measure after O-ring
```

### 7.2 State machine

![Firmware state machine](images/firmware-state-machine.png)

```mermaid
stateDiagram-v2
    [*] --> BOOT
    BOOT --> SYNC_TIME
    SYNC_TIME --> HOME_SEEK: home stale
    SYNC_TIME --> DECIDE: home fresh
    HOME_SEEK --> DECIDE: magnet found
    HOME_SEEK --> FAULT: step budget exhausted
    DECIDE --> MOVE: daylight and turn due
    DECIDE --> IDLE: night or not due
    MOVE --> SLEEP
    IDLE --> SLEEP
    FAULT --> SLEEP
    SLEEP --> SYNC_TIME: timer wake
```

Rules:

- Coils energized only in `MOVE` and `HOME_SEEK`.
- `HOME_SEEK` has a step budget a bit over one platter turn. No infinite creep.
- `FAULT` logs, releases coils, sleeps, retries next wake.
- Deep sleep clears ordinary RAM. Persist heading, last home date, and next wake in RTC memory. Persist calibration in NVS.

### 7.3 Scheduling and NTP

On first boot, join Wi-Fi, call NTP, set timezone. After that, sync when the last sync is older than a day, or when the clock looks unset.

v0 daylight is a configured local window, for example 08:00–18:00, not a solar calculator. Turns every 2 hours inside the window. Night wakes only to reach the next morning slot.

![Daily timeline](images/daily-timeline.png)

NTP gives civil time. It does not give sun position. That is enough for "turn during the day."

### 7.4 Homing

Daily, before the first daylight turn:

1. Energize coils.
2. Step slowly in one direction.
3. Stop when GPIO27 falls (magnet under the hall sensor).
4. Optionally back off a few steps and creep forward to the same edge.
5. Set heading to 0. Release coils.

If the magnet is missed, the platter may have slipped, the magnet flipped, or the sensor is unpowered. Fault and retry. Do not keep spinning.

South pole must face the A3144 marked side. Mark the magnet with a paint dot after the first successful home.

### 7.5 Deep sleep and power budget

Between events the ESP32 enters timer deep sleep. The motor is already off.

| Mode | Rough current at 5 V | Notes |
| --- | --- | --- |
| Step + MCU awake, Wi-Fi off | 300–400 mA | Motor dominates |
| MCU awake, Wi-Fi on | 80–250 mA | NTP / join spikes |
| Deep sleep, bare module | tens of µA | Not this DevKit |
| Deep sleep, USB DevKit | often 5–15 mA | USB-UART chip + regulator stay up |

Wall power makes DevKit sleep current acceptable. A battery build would need a board without the always-on USB chip.

Five daylight turns × ~30 s is a few minutes of motor-on time per day. Energy is cheap. Heat and coil life are the reasons to release the coils.

### 7.6 Failure modes

| Failure | Symptom | Response |
| --- | --- | --- |
| Wheel slip | Quarter turn looks short | Daily home; raise preload; clean rim |
| Missed steps | Motor buzzes, platter still | Slow the step rate; check 5 V under load |
| Hall never trips | Home timeout | Flip magnet; confirm 5 V on A3144; confirm pull-up |
| Hall always tripped | Home immediately | Magnet parked on the sensor; move it |
| No NTP | Clock unset | Do not turn; retry Wi-Fi next wake |
| Brownout on step | ESP32 resets | Adapter too weak, or motor on 3V3; use 5 V 2 A |
| Water on boards | Corrosion, shorts | Raise electronics; keep saucer under pot only |
| Coil left on | Motor hot, wasted power | Release all IN pins after every move |

### 7.7 Testing strategy

Test like a service: unit, then hardware-in-loop, then soak.

- **Host / unit:** step-count math, daylight window, next-wake calculation. No board required.
- **Bench, motor only:** IN1–IN4 order, coil release, 5 V rail sag.
- **Bench, hall:** idle HIGH, magnet LOW, south pole orientation.
- **Bench, platter unloaded:** one motor turn vs measured rim travel. Derive `WHEEL_DIAMETER_MM`.
- **Loaded 1.28 kg, then 3 kg:** slip, stall, home repeatability.
- **Soak:** 48 h on the sill. Log homes, turns, NTP failures.

A turn is correct if a tape mark on the platter advances 90° ± 10° before home, and returns to the mark after home.

---

## 8. Power

- Supply: 5 V 2 A USB adapter.
- ESP32: VIN from 5 V. On-board regulator makes 3.3 V.
- Motor: 5 V through ULN2003. Never 3V3.
- Hall: 5 V VCC, 3.3 V logic.
- Common GND.
- Adapter 2-pack is in the cart; one runs the plant, one is spare.

USB from a laptop can flash firmware. Do not rely on a laptop port as the field supply while the motor steps.

---

## 9. Water safety

The pot sits in an 8 in saucer. Overflow stays in the saucer.

Electronics live **outside** the platter edge and **higher** than the saucer rim. The hall sensor can sit low if it stays dry; keep its leads dripped away from the tray. After watering, empty standing water. Do not run wires across the saucer.

---

## 10. Risks

| Risk | Why it matters | Mitigation |
| --- | --- | --- |
| Friction slip | Heading drifts | Daily home; measure wheel; preload |
| O-ring walk-off | Drive lost | Seat 12×3 on the tooth OD; printed hub later |
| Lazy susan too stiff | Stall at 3 kg | Test loaded spin by hand first |
| A3144 on 3.3 V | Sensor never switches | Power from 5 V |
| 5 V into GPIO | ESP32 damage | Pull hall up to 3.3 V only |
| Strapping pin misuse | Board will not boot | Stick to the pin table |
| DevKit sleep current | Irrelevant on wall power | Note it if a battery version appears |
| Wi-Fi down | No clock | Skip turns until NTP works |
| Water | Shorts | Saucer + raised boards |

---

## 11. Build and test plan

Phased. Do not put the plant on until phase 4.

**Phase 0 — measure.** Platter diameter, rim material, loaded spin by hand, pot mass wet and dry.

**Phase 1 — motor on the bench.** Wire ULN2003, confirm direction and coil release. Serial log only.

**Phase 2 — hall.** 5 V, pull-up, magnet polarity, GPIO27.

**Phase 3 — friction drive, no plant.** Mount motor, fit O-ring, set preload, measure wheel diameter, calibrate steps per platter degree.

**Phase 4 — load.** 1.28 kg dummy, then 3 kg. Watch slip and stall.

**Phase 5 — schedule.** NTP, daylight window, deep sleep, daily home. Soak 48 h.

**Phase 6 — plant.** Saucer, watering routine, confirm boards stay dry.

v1 after soak: BH1750 skip-if-dark, then a status page or Home Assistant.

---

## 12. Bill of materials

Cart prices. Multi-packs leave spares. Owned parts cost nothing new.

| Item | Purpose | Status | Pack cost |
| --- | --- | --- | --- |
| ESP32-WROOM-32 DevKit | Controller, Wi-Fi, NTP | Owned | — |
| Lazy susan, 10–12 in | Platter | Owned (Goodwill) | — |
| Wood block and screws | Motor mount | Owned / shop | — |
| 28BYJ-48 + ULN2003, 5-pack | Drive | To buy | $14.79 |
| A3144, 5-pack | Home sensor, bare chip | To buy | $6.29 |
| 6×3 mm neodymium magnets, 60-pack | Home target | To buy | $6.99 |
| GT2 20T pulley, 5 mm bore, 5-pack | Drive wheel hub | To buy | $6.99 |
| NBR O-ring kit (12×3, 13×3, 14×2.5, 16×2) | Tire | To buy | $5.99 |
| Dupont jumper kit | Breadboard wiring | To buy | $5.97 |
| 400-point breadboard, 3-pack | Prototype wiring | To buy | $6.59 |
| 5 V 2 A USB adapter, 2-pack | Field power | To buy | $6.99 |
| 8 in plant saucer, 6-pack | Drip tray | To buy | $8.99 |
| BH1750, 3-pack | Optional v1 light sensor | Bought, unused in v0 | $8.09 |
| 10 kΩ resistor | Optional hall pull-up | Optional | ~$0 |

To-buy cart without BH1750: **$69.59**. With BH1750: **$77.68**. One of each active part is used; the rest are spares.

A separate [BOM.md](BOM.md) repeats this table for the folder README.

---

## 13. Future work

- Firmware project in this folder.
- BH1750: skip a turn when the sill is dark.
- Local web page: last home, next turn, fault.
- Home Assistant MQTT or ESPHome-style entity.
- Printed hub if the O-ring tire is unreliable.
- Sunrise/sunset from NTP date + lat/long, still no sun tracking.
- Stall detect from missed home or a second hall mark.

---

## 14. Glossary

| Term | Meaning |
| --- | --- |
| GPIO | A chip pin firmware can read or drive. |
| GND | Shared 0 V reference. |
| Pull-up | Resistor that holds a line high until something pulls it low. |
| Open collector | Output that can only pull low. Needs a pull-up. |
| Stepper | Motor that moves in counted steps. |
| ULN2003 | Driver chip that sinks coil current for the ESP32. |
| Unipolar stepper | Coils with a common + wire; needs only low-side switches. |
| Half-step | Drive sequence with twice the steps of full-step; smoother. |
| Friction drive | Wheel pressed to a rim; no teeth. |
| Preload | Steady squeeze between tire and rim. |
| NTP | Network time protocol. Sets the clock over Wi-Fi. |
| Deep sleep | ESP32 low-power mode; timer or pin can wake it. |
| RTC memory | Small RAM that survives deep sleep. |
| NVS | Flash key-value store on ESP32. Survives power loss. |
| Strapping pin | GPIO sampled at reset to choose boot mode. |
| Lazy susan | Turntable bearing. Here, the plant platter. |
| Homing | Seeking a known pose, here the magnet. |
| BH1750 | I2C ambient light sensor. Optional v1. |

---

## Image sources

Diagrams in `images/` were drawn for this whitepaper. SVG sources sit next to the PNGs.

- ESP32 photo: Ubahnverleih, CC0, [Commons](https://commons.wikimedia.org/wiki/File:ESP32_Espressif_ESP-WROOM-32_Dev_Board.jpg)
- Stepper + ULN2003 photo: Kushagra Keshari, CC BY-SA 4.0, [Commons](https://commons.wikimedia.org/wiki/File:28BYJ-48_unipolar_stepper_motor_with_ULN2003_driver.jpg)
