# Plant rotator

Battery-powered ESP32 lazy-susan turntable that quarter-turns a houseplant in daylight so each side gets window light. Field controller is a FireBeetle 2 ESP32-E on two parallel 18650 cells. The owned DevKit is a wall-powered alternative.

**Status:** v0, design only. No firmware in this folder yet.

![Plant rotator overview](images/hero-overview.png)

- [Whitepaper](WHITEPAPER.md) — requirements, wiring, torque math, firmware plan, power budget
- [BOM](BOM.md) — owned vs to-buy, purchase links, and pack prices

Planning budget: about **59 mAh/day**, about **80 days** from 80% of a 6000 mAh pack.

## Next steps

1. Buy the to-buy rows on the BOM. Measure the lazy susan and the fitted O-ring wheel.
2. Cut the FireBeetle LED pad, set the boost to 5.0 V, and confirm sleep current before mounting the plant.
3. Bench-test the motor, driver, and hall sensor.
4. Add the firmware project and soak-test on battery.
