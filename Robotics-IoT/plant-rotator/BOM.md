# Plant rotator BOM

v0 planning list. Multi-packs leave spares. Prices checked Dec 30, 2026.

| Item | Spec | Purpose | Status | Cost | Link |
| --- | --- | --- | --- | --- | --- |
| DFRobot FireBeetle 2 ESP32-E | DFR0654-F with headers; ESP32-WROOM-32E; USB-C; PH2.0 Li-ion jack; 500 mA charger; ~13 µA sleep after LED pad cut. Not on Amazon at a sane price. | Field controller | To buy | $9.90 | [DFRobot](https://www.dfrobot.com/product-2195.html) |
| Protected 18650 cells, 2 | Samsung 35E protected button top, 3500 mAh, $11.99 each. Alternate: Panasonic NCR18650GA 3450 mAh protected button top, $12.99 each. | Parallel pack | To buy | $23.98 | [18650 Store](https://www.18650batterystore.com/products/samsung-35e-protected) · [Alt](https://www.18650batterystore.com/products/panasonic-ncr18650ga-3450mah-battery-protected-button-top) |
| 2×18650 holder | DORHEA holders with pins, 6-pack. Not prewired; wire the two slots in parallel. | Pack mechanics | To buy | $6.64 | [Amazon](https://www.amazon.com/dp/B09CKZZRG7) |
| PH2.0 pigtail | 20 sets male+female, 10 cm silicone wire, 2-pin PH2.0. Check polarity. | Holder to FireBeetle | To buy | $6.99 | [Amazon](https://www.amazon.com/dp/B0D7Q9HJLQ) |
| MT3608 boost module | Eiechip 10-pack with micro-USB. Input 2–24 V, set output to 5.0 V. Listing shows no EN pin broken out (only VIN+/VIN-/OUT+/OUT-); the EN pull-down plan needs the EN pad found on the board or another way to gate power. | 5 V for ULN2003 and A3144 | To buy | $11.99 | [Amazon](https://www.amazon.com/dp/B07RNBJK5F) |
| 100 kΩ resistor | California JOS 100-pack, 1/2 W, 1% | Boost EN pull-down | To buy | $3.99 | [Amazon](https://www.amazon.com/dp/B0BDKTRNK8) |
| ESP32-WROOM-32 DevKit | Owned board | Wall-powered alternative only | Owned | — | — |
| Lazy susan, 10–12 in | Thrifted turntable. Backup: 10 in bamboo lazy susan, $8.49. | Platter | Owned | — | [Amazon](https://www.amazon.com/dp/B0DWK7JXG4) |
| Wood block and screws | Shop stock | Motor mount | Owned | — | — |
| 28BYJ-48 + ULN2003, 5-pack | HiLetgo; 5 V unipolar geared stepper | Drive | To buy | $14.79 | [Amazon](https://www.amazon.com/dp/B00LPK0E5A) |
| A3144, 5-pack | HiLetgo hall sensor modules, 4.5–24 V | Home sensor | To buy | $6.29 | [Amazon](https://www.amazon.com/dp/B01NBE2XIR) |
| 6×3 mm neodymium magnets, 60-pack | VSKIZ small disc magnets | Home target | To buy | $6.99 | [Amazon](https://www.amazon.com/dp/B0BW91ZTKZ) |
| GT2 20T pulley, 5-pack | WINSINN; 5 mm bore, set screw | Drive wheel hub | To buy | $6.99 | [Amazon](https://www.amazon.com/dp/B077GNZK3J) |
| NBR O-ring kit | Romeda; 1,050 pcs, 21 sizes, includes 12×3, 13×3, 14×2.5, 16×2 | Tire | To buy | $5.99 | [Amazon](https://www.amazon.com/dp/B0D9LK4GBJ) |
| Dupont jumper kit | 120 pcs M-M/M-F/F-F | Breadboard wiring | To buy | $5.97 | [Amazon](https://www.amazon.com/dp/B0BRTJXND9) |
| 400-point breadboard, 3-pack | ELEGOO half-size breadboard | Prototype wiring | To buy | $6.59 | [Amazon](https://www.amazon.com/dp/B01EV640I6) |
| 5 V USB adapter, 2-pack | 5 V 2 A, UL listed | Charge the pack; wall DevKit supply | To buy | $6.99 | [Amazon](https://www.amazon.com/dp/B0FGCDBCNM) |
| 8 in plant saucer, 6-pack | Plastic saucer | Drip tray | To buy | $8.99 | [Amazon](https://www.amazon.com/dp/B0D7M84KZS) |
| BH1750, 3-pack | HiLetgo I2C light sensor | Optional v1 | Optional (v1) | $8.09 | [Amazon](https://www.amazon.com/dp/B00M0F29OS) |
| 10 kΩ resistor | 1/4 W | Optional hall pull-up | Optional | ~$0 | — |

Motion cart: **$69.59**. Battery add-on: **$63.49**. Field to-buy without BH1750: **$133.08**. With BH1750: **$141.17**.

Full design notes: [WHITEPAPER.md](WHITEPAPER.md).
