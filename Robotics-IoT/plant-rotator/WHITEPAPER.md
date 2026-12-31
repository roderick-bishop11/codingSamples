# ESP32 plant rotator — v0 whitepaper

Status: design only. No firmware project in this folder yet.

![Plant rotator overview](images/hero-overview.png)

A lazy susan carries a houseplant. A battery-powered FireBeetle 2 ESP32-E turns the platter a quarter turn every couple of daylight hours so each side of the plant sees the window. A hall sensor finds home once a day and cancels slip from the friction drive. The machine can sit anywhere in the room. USB-C is only for charging and flashing.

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
| R6 | Controller is a low-power ESP32 board with Li-ion charging. Field board: DFRobot FireBeetle 2 ESP32-E. The owned DevKit is a wall-powered alternative only. |
| R7 | Find a repeatable home with a hall sensor and a magnet. Re-home once a day. |
| R8 | Run from two protected 18650 cells in parallel. Target runtime is months per charge. |
| R9 | Get time from Wi-Fi / NTP. Turn 90° every couple of hours in daylight only. Planning day: 6 turns. |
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
4. **Control.** FireBeetle 2 ESP32-E: time, schedule, step pulses, sleep, battery sense.
5. **Power.** Two 18650 cells in parallel, onboard charger, switched 5 V boost for the motor and hall sensor. Common ground.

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

Field board: **DFRobot FireBeetle 2 ESP32-E** (DFR0654). Same ESP32-WROOM-32E family as a common DevKit, plus the pieces a battery build needs:

- Deep sleep about 12 µA after cutting the low-power pad that feeds the RGB LED. Stock, that LED costs about 500 µA.
- USB-C for flashing and charging.
- Onboard single-cell Li-ion charger, 500 mA max. Charge only through USB.
- PH2.0 battery jack, 3.7–4.2 V.
- Onboard 1 MΩ / 1 MΩ divider from the battery to GPIO34.

Kept the FireBeetle over an Adafruit Feather ESP32 V2 because the Feather sleeps nearer 70 µA and costs more. The FireBeetle wins on sleep current if the pad is cut. Cutting that pad is a one-time knife stroke, not a redesign.

On battery, the FireBeetle `VCC` pin is battery voltage, about 3.7–4.2 V, not 5 V. The motor and the A3144 cannot run from `VCC` or `3V3`. They need the boost in §8.

**Wall-powered alternative.** The owned ESP32-WROOM-32 DevKit still works if the rotator stays next to an outlet. Power it from the 5 V adapter, skip the pack and the boost, and use the DevKit pin map in §5.3. Do not use that DevKit on battery: its USB-UART chip and regulator draw milliamps in deep sleep. See §8.2.

![ESP32-WROOM-32 DevKit](images/photo-esp32-devkit.jpg)

*Wall-powered alternative. Photo: Ubahnverleih, [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/), via [Wikimedia Commons](https://commons.wikimedia.org/wiki/File:ESP32_Espressif_ESP-WROOM-32_Dev_Board.jpg). Resized.*

### 4.7 Power

Battery power is the field design. Details, budget, and runtime are in §8. Short version:

- Pack: two protected 18650 cells in **parallel**, about 6000 mAh, 3.0–4.2 V.
- FireBeetle runs from the pack.
- A 5 V boost feeds the ULN2003 and the A3144, and is switched off between moves.
- USB-C charges the pack. A USB power bank is a poor field supply.

Share GND. Do not power the motor from `3V3`.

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

Chosen pins on the FireBeetle 2 ESP32-E:

| Function | GPIO | Why |
| --- | --- | --- |
| ULN2003 IN1 | 25 | Output, not strapping, not flash |
| ULN2003 IN2 | 26 | Same |
| ULN2003 IN3 | 16 | Same; broken out as D11 |
| ULN2003 IN4 | 17 | Same; broken out as D10 |
| A3144 OUT | 4 | Input with internal pull-up. GPIO27 is the onboard user button, so the hall moved off it. |
| Boost enable | 13 | Output. 100 kΩ pull-down so sleep turns the boost off. |
| Battery sense | 34 | Onboard divider. Input-only is fine for ADC. |
| BH1750 SDA (v1) | 21 | Default I2C |
| BH1750 SCL (v1) | 22 | Default I2C |

GPIO14 is avoided for coils: some cores pulse it during boot and the motor can twitch.

### 5.2 Connection table

| From | To | Notes |
| --- | --- | --- |
| Pack + / − | FireBeetle PH2.0 | Parallel pair, protected cells, matched voltage |
| Pack + | Boost VIN | Boost input |
| GPIO13 | Boost EN | HIGH = 5 V on. 100 kΩ from EN to GND. |
| Boost 5 V | ULN2003 +, A3144 pin 1 | Only while enabled |
| Pack GND | FireBeetle GND, boost GND, ULN2003 −, A3144 pin 2 | Common ground |
| GPIO25 | ULN2003 IN1 | 3.3 V logic |
| GPIO26 | ULN2003 IN2 | |
| GPIO16 | ULN2003 IN3 | |
| GPIO17 | ULN2003 IN4 | |
| GPIO4 | A3144 pin 3 | `INPUT_PULLUP`, or 10 kΩ to 3V3 |
| FireBeetle 3V3 | pull-up rail only | Never to A3144 VCC |
| ULN2003 socket | 28BYJ-48 plug | Keyed; red is +5 V common |
| USB-C | charger / laptop | Charge and flash. Not the field supply. |

Hall idle reads HIGH. Magnet present reads LOW.

If the boost module ties EN to VIN, do not fight that trace. Put a P-channel MOSFET or load switch on the boost output and drive that from GPIO13 instead.

### 5.3 Wall-powered DevKit pin map

Only for the owned DevKit on a 5 V adapter:

| Function | GPIO |
| --- | --- |
| ULN2003 IN1–IN4 | 25, 26, 32, 33 |
| A3144 OUT | 27 |
| Adapter 5 V | DevKit VIN, ULN2003 +, A3144 VCC |

No boost enable. No battery ADC.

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

At 10 RPM half-step the move takes about 24 s. Planning speed for the battery budget is **4 RPM**, about **60 s** per 90° turn. That is slower than the motor can go, and kinder to a loaded platter. First bring-up stays at or below 4 RPM.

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
static const int PIN_IN3 = 16;
static const int PIN_IN4 = 17;
static const int PIN_HALL = 4;
static const int PIN_BOOST_EN = 13;
static const int PIN_VBAT = 34;  // onboard divider; voltage = ADC * 2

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

- Boost enabled, then coils energized, only in `MOVE` and `HOME_SEEK`.
- Before sleep: coils off, boost enable low.
- `HOME_SEEK` has a step budget a bit over one platter turn. No infinite creep.
- `FAULT` logs, releases coils, sleeps, retries next wake.
- Deep sleep clears ordinary RAM. Persist heading, last home date, and next wake in RTC memory. Persist calibration in NVS.

### 7.3 Scheduling and NTP

On first boot, join Wi-Fi, call NTP, set timezone. After that, sync when the last sync is older than a day, or when the clock looks unset.

v0 daylight is a configured local window, for example 08:00–18:00, not a solar calculator. Turns every 2 hours inside the window: 08:00, 10:00, 12:00, 14:00, 16:00, 18:00. That is 6 turns. Night wakes only to reach the next morning slot.

![Daily timeline](images/daily-timeline.png)

NTP gives civil time. It does not give sun position. That is enough for "turn during the day."

### 7.4 Homing

Daily, before the first daylight turn:

1. Enable the boost. Wait a few milliseconds. Energize coils.
2. Step slowly in one direction.
3. Stop when GPIO4 falls (magnet under the hall sensor).
4. Optionally back off a few steps and creep forward to the same edge.
5. Set heading to 0. Release coils.

If the magnet is missed, the platter may have slipped, the magnet flipped, or the sensor is unpowered. Fault and retry. Do not keep spinning.

South pole must face the A3144 marked side. Mark the magnet with a paint dot after the first successful home.

### 7.5 Deep sleep

Between events the FireBeetle enters timer deep sleep. Firmware drops boost enable first, then coils. The daily energy math is in §8. Sleep only works if the RGB LED pad is cut and the boost is off.

### 7.6 Failure modes

| Failure | Symptom | Response |
| --- | --- | --- |
| Wheel slip | Quarter turn looks short | Daily home; raise preload; clean rim |
| Missed steps | Motor buzzes, platter still | Slow the step rate; check 5 V under load |
| Hall never trips | Home timeout | Flip magnet; confirm 5 V on A3144; confirm pull-up |
| Hall always tripped | Home immediately | Magnet parked on the sensor; move it |
| No NTP | Clock unset | Do not turn; retry Wi-Fi next wake |
| Brownout on step | ESP32 resets | Pack sag, boost set low, or motor on 3V3; measure 5 V under load |
| Boost left on | Pack dies in weeks | EN pull-down; measure sleep current |
| Low battery | Turns stop | See §8.8; charge over USB-C |
| Water on boards | Corrosion, shorts | Raise electronics; keep saucer under pot only |
| Coil left on | Motor hot, wasted power | Release all IN pins after every move |

### 7.7 Testing strategy

Test like a service: unit, then hardware-in-loop, then soak.

- **Host / unit:** step-count math, daylight window, next-wake calculation. No board required.
- **Bench, motor only:** IN1–IN4 order, coil release, 5 V rail sag.
- **Bench, hall:** boost on, idle HIGH, magnet LOW, south pole orientation. Boost off: hall reads dead.
- **Bench, sleep current:** pad cut, boost off, meter in series with the pack. Target under 50 µA.
- **Bench, platter unloaded:** one motor turn vs measured rim travel. Derive `WHEEL_DIAMETER_MM`.
- **Loaded 1.28 kg, then 3 kg:** slip, stall, home repeatability.
- **Soak:** 48 h on the sill. Log homes, turns, NTP failures.

A turn is correct if a tape mark on the platter advances 90° ± 10° before home, and returns to the mark after home.

---

## 8. Power

![Battery power path](images/power-path.png)

Field power is a battery pack. The rotator can sit anywhere in the room. USB-C charges the pack and flashes firmware. It is not the field supply.

### 8.1 Hardware, college-freshman level

A battery stores charge. This pack is two 18650 lithium-ion cells. Each cell is about 3.7 V nominal and 3000 mAh. **Parallel** means both positives tied together and both negatives tied together. Voltage stays one cell. Capacity adds: about 6000 mAh. **Series** would make 7.4 V and destroy the FireBeetle. The holder must be a parallel holder.

Each cell is **protected**: a small board on the cell cuts off on over-charge, over-discharge, and short circuit. Match the two cells: same model, same voltage before they share a holder.

The FireBeetle runs straight from that pack. Its regulator makes 3.3 V for the chip. The motor wants 5 V and about 240 mA. A **boost converter** raises battery voltage to 5 V. Same energy, higher voltage, so the battery current is higher than the 5 V current.

The boost and the A3144 waste current even when idle. Firmware turns the boost on only for a move or a home seek, then turns it off. A 100 kΩ resistor from boost EN to GND makes "off" the default if the GPIO floats in sleep.

USB-C on the FireBeetle charges the pack at up to 500 mA. A full 6000 mAh charge takes on the order of 12–14 hours. Charge indoors, then unplug.

### 8.2 Why a typical DevKit dies on battery

A bare ESP32 in deep sleep draws about 10 µA. A USB DevKit is not a bare ESP32.

Two parts stay awake:

- The **USB-UART chip** (CP2102 or CH340) converts USB to serial. On many DevKits it is powered whenever the board has power, USB cable or not.
- The **LDO regulator** drops 5 V to 3.3 V. Cheap LDOs burn a milliamp or more just to stay on. The AMS1117 class is the usual offender.

Together they often draw **5–15 mA** in "deep sleep." At 8 mA, a 6000 mAh pack lasts `6000 / (8 × 24) ≈ 31` days, and that ignores the motor. Sleep, not stepping, dominates.

The FireBeetle avoids that trap. Its CH340 is powered from USB only. Its RT9080 regulator is a microamp LDO. After the RGB LED pad is cut, measured deep sleep is about 12 µA. Leave the pad intact and the LED alone costs about 500 µA.

### 8.3 Daily energy budget

Young-professional version: treat the day as a duty cycle and convert every load to pack mAh.

Planning inputs, checked:

| Input | Value | Why |
| --- | --- | --- |
| Turns per day | 6 | 08:00 through 18:00, every 2 h |
| Time per 90° turn | 60 s | Ratio ≈ 16, 4 motor turns, 4 RPM half-step. 10 RPM would be ~24 s; 60 s is the conservative loaded plan. |
| Motor current | 240 mA at 5 V | Two coils, planning figure |
| Home seek | 120 s average | Half a platter turn. Worst case 240 s. |
| Boost efficiency | 85% | MT3608-class, moderate load |
| Pack voltage | 3.7 V | Nominal |
| FireBeetle sleep | 13 µA | After pad cut |
| NTP | 20 s at 120 mA | One sync per day, boost off |

5 V current back to the pack:

```
I_pack = I_5V * 5.0 / (3.7 * 0.85)
```

During a move, 5 V loads are motor 240 mA + A3144 5 mA + driver LEDs ~2 mA ≈ 247 mA. Pack current for that rail ≈ 393 mA. Add FireBeetle awake ≈ 45 mA. **About 438 mA from the pack while stepping.**

Motion time, typical day: `6 × 60 + 120 = 480 s`.

| Item | Time | Pack mAh |
| --- | --- | --- |
| Six turns + average home, boost and MCU | 480 s at ~438 mA | 58.4 |
| Daily Wi-Fi NTP | 20 s at ~122 mA | 0.7 |
| Deep sleep | 23.85 h at 0.013 mA | 0.3 |
| **Total, typical day** | | **59 mAh** |

Worst-case home (full platter turn, 240 s) raises the day to about **74 mAh**.

Sleep is no longer the budget. Motion is. That is the point of the board change and the switched boost.

If the A3144 stayed on all day, 5 mA at 5 V is about 8 mA from the pack, **190 mAh/day**, three times the whole motion budget. The hall rides the switched boost for that reason.

### 8.4 Runtime

Usable capacity is not the label. Stop near 3.4 V, leave margin for age and cold. Use **80% of 6000 mAh = 4800 mAh**.

```
typical: 4800 / 59 ≈ 81 days ≈ 2.7 months
worst home: 4800 / 74 ≈ 65 days ≈ 2.1 months
```

Target "months per charge" holds, at about two to three months, not a year. Faster stepping (30 s turns) would stretch that, but 60 s is the planning number.

A DevKit at 8 mA sleep would spend 192 mAh/day before the motor moved.

### 8.5 Pack

- Two protected 18650 Li-ion cells, about 3000 mAh each, in parallel.
- Parallel 2-cell holder.
- PH2.0 pigtail into the FireBeetle battery jack. Check polarity before the first plug-in. Many pigtails are reversed.
- Do not mix a charged cell with an empty cell.

### 8.6 Boost switching

Preferred: MT3608 module with the EN pin brought out, set to 5.0 V with a meter **before** the motor is connected. GPIO13 drives EN. 100 kΩ EN to GND.

The Eiechip 10-pack on the [BOM](BOM.md) listing shows no EN pin broken out (only VIN+/VIN-/OUT+/OUT-). Find the EN pad on the board, or use another way to gate power.

MT3608 quiescent current is about 100–200 µA even with no load. Left on for 24 h that is about 4 mAh/day, small next to motion, but the A3144 on that same rail is not small. Switch the whole 5 V rail off.

If EN is tied to VIN on the module, switch the 5 V output with a P-channel MOSFET or a load switch from GPIO13.

### 8.7 Why a USB power bank is a bad fit

A phone power bank watches load current. When the load falls to a few tens of milliamps, many banks decide the phone is done and **shut off**. This rotator sleeps at microamps for hours. The bank turns off, the ESP32 dies, and the schedule is gone.

A bank also adds its own boost converter and protection board, with quiescent current this project just spent effort removing. Use bare cells and the FireBeetle charger.

### 8.8 Low battery

GPIO34 reads the onboard divider. Firmware multiplies the ADC voltage by 2.

| Pack voltage | Behavior |
| --- | --- |
| Above 3.50 V | Normal schedule |
| 3.40–3.50 V | Skip NTP retries. Keep turning. Log low battery. |
| Below 3.40 V | Stop motion. Deep sleep. Wake every hour only to re-read voltage. |
| USB-C plugged in | Charge. Resume when voltage recovers. |

The cell protection board is the last cutoff, near 2.5–3.0 V. Firmware stops earlier so the pack is not run into that cliff every cycle.

### 8.9 Indoor solar

Daily use is about 59 mAh × 3.7 V ≈ 0.22 Wh. A small indoor panel away from a window often harvests less than that on a cloudy day, and the plant already wants the bright spot. Solar away from the window is not worth the extra parts. Recharge over USB-C every couple of months.

### 8.10 Wall-powered alternative

If the rotator stays by an outlet, the owned DevKit plus the 5 V 2 A adapter is still valid. Adapter to DevKit VIN, ULN2003 `+`, and A3144 VCC. No pack, no boost. Sleep current no longer matters.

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
| DevKit sleep current | 5–15 mA kills a pack in weeks | Field board is the FireBeetle; cut the LED pad |
| Boost or hall left on | Pack drains between moves | GPIO13 enable, pull-down, sleep-current test |
| Series 18650 holder | 7.4 V into a 4.2 V charger | Parallel holder only |
| USB power bank | Auto-off at low load | Do not use as the field supply |
| Wi-Fi down | No clock | Skip turns until NTP works |
| Water | Shorts | Saucer + raised boards |

---

## 11. Build and test plan

Phased. Do not put the plant on until phase 4.

**Phase 0 — measure.** Platter diameter, rim material, loaded spin by hand, pot mass wet and dry.

**Phase 1 — motor on the bench.** Boost at 5.0 V, wire ULN2003, confirm direction and coil release. Serial log only.

**Phase 1b — sleep current.** Cut the FireBeetle LED pad. Boost off. Pack current under 50 µA.

**Phase 2 — hall.** Boost on, pull-up, magnet polarity, GPIO4.

**Phase 3 — friction drive, no plant.** Mount motor, fit O-ring, set preload, measure wheel diameter, calibrate steps per platter degree.

**Phase 4 — load.** 1.28 kg dummy, then 3 kg. Watch slip and stall.

**Phase 5 — schedule.** NTP, daylight window, deep sleep, daily home, low-battery cutoff. Soak 48 h on battery.

**Phase 6 — plant.** Saucer, watering routine, confirm boards stay dry.

v1 after soak: BH1750 skip-if-dark, then a status page or Home Assistant.

---

## 12. Bill of materials

Pack prices checked Dec 30, 2026. Multi-packs leave spares. Owned parts cost nothing new. Purchase links live in [BOM.md](BOM.md).

| Item | Purpose | Status | Pack cost |
| --- | --- | --- | --- |
| DFRobot FireBeetle 2 ESP32-E, DFR0654-F with headers | Field controller, charger, battery jack | To buy | $9.90 |
| Protected 18650 Li-ion, Samsung 35E 3500 mAh, 2 cells | Parallel pack | To buy | $23.98 |
| 2×18650 holder, DORHEA 6-pack with pins | Pack mechanics; wire slots in parallel | To buy | $6.64 |
| PH2.0 pigtail, 20-set | Holder to FireBeetle jack | To buy | $6.99 |
| MT3608 boost module, Eiechip 10-pack | 5 V for motor and hall | To buy | $11.99 |
| 100 kΩ resistor, 100-pack | Boost EN pull-down | To buy | $3.99 |
| ESP32-WROOM-32 DevKit | Wall-powered alternative | Owned | — |
| Lazy susan, 10–12 in | Platter | Owned (Goodwill) | — |
| Wood block and screws | Motor mount | Owned / shop | — |
| 28BYJ-48 + ULN2003, 5-pack | Drive | To buy | $14.79 |
| A3144, 5-pack | Home sensor modules | To buy | $6.29 |
| 6×3 mm neodymium magnets, 60-pack | Home target | To buy | $6.99 |
| GT2 20T pulley, 5 mm bore, 5-pack | Drive wheel hub | To buy | $6.99 |
| NBR O-ring kit (12×3, 13×3, 14×2.5, 16×2) | Tire | To buy | $5.99 |
| Dupont jumper kit | Breadboard wiring | To buy | $5.97 |
| 400-point breadboard, 3-pack | Prototype wiring | To buy | $6.59 |
| 5 V USB adapter, 2-pack | Charge the pack; also feeds the wall DevKit | To buy | $6.99 |
| 8 in plant saucer, 6-pack | Drip tray | To buy | $8.99 |
| BH1750, 3-pack | Optional v1 light sensor | Optional (v1) | $8.09 |
| 10 kΩ resistor | Optional hall pull-up | Optional | ~$0 |

Motion cart: **$69.59**. Battery add-on: **$63.49**. Field to-buy without BH1750: **$133.08**. With BH1750: **$141.17**. One of each active part is used; the rest are spares.

The Eiechip MT3608 listing shows no EN pin broken out. The EN pull-down plan needs the EN pad found on the board or another way to gate power. See [BOM.md](BOM.md).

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
| Boost converter | Chip that raises battery voltage to 5 V. |
| Parallel cells | Cells tied + to + and − to −. Voltage stays one cell; capacity adds. |
| Quiescent current | Current a chip draws while doing no useful work. |
| 18650 | Cylindrical Li-ion cell, 18 mm by 65 mm. |

---

## Image sources

Diagrams in `images/` were drawn for this whitepaper. SVG sources sit next to the PNGs.

- ESP32 photo: Ubahnverleih, CC0, [Commons](https://commons.wikimedia.org/wiki/File:ESP32_Espressif_ESP-WROOM-32_Dev_Board.jpg)
- Stepper + ULN2003 photo: Kushagra Keshari, CC BY-SA 4.0, [Commons](https://commons.wikimedia.org/wiki/File:28BYJ-48_unipolar_stepper_motor_with_ULN2003_driver.jpg)
