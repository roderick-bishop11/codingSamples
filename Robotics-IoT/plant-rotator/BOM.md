# Plant rotator BOM

v0 planning list. Multi-packs leave spares. Motion-part prices are the original cart totals. Battery-part prices are rough.

| Item | Spec | Purpose | Status | Cost |
| --- | --- | --- | --- | --- |
| DFRobot FireBeetle 2 ESP32-E | DFR0654-F with headers; ESP32-WROOM-32E; USB-C; PH2.0 Li-ion jack; 500 mA charger; ~13 µA sleep after LED pad cut | Field controller | To buy | ~$9.90 |
| Protected 18650 cells, 2 | ~3000 mAh each, 3.7 V, protection PCB, button top preferred | Parallel pack, ~6000 mAh | To buy | ~$20 |
| 2×18650 holder | Parallel, not series; leads | Pack mechanics | To buy | ~$2 |
| PH2.0 pigtail | 2-pin PH2.0, check polarity | Holder to FireBeetle | To buy | ~$1 |
| MT3608 boost module | Input 2–24 V, set output to 5.0 V, EN pin accessible | 5 V for ULN2003 and A3144 | To buy | ~$2 |
| 100 kΩ resistor | 1/4 W | Boost EN pull-down | To buy | ~$0 |
| ESP32-WROOM-32 DevKit | Owned board | Wall-powered alternative only | Owned | — |
| Lazy susan, 10–12 in | Thrifted turntable | Platter | Owned | — |
| Wood block and screws | Shop stock | Motor mount | Owned | — |
| 28BYJ-48 + ULN2003, 5-pack | 5 V unipolar geared stepper | Drive | To buy | $14.79 |
| A3144, 5-pack | Bare hall switch, 4.5–24 V | Home sensor | To buy | $6.29 |
| 6×3 mm neodymium magnets, 60-pack | Small disc magnets | Home target | To buy | $6.99 |
| GT2 20T pulley, 5-pack | 5 mm bore, set screw | Drive wheel hub | To buy | $6.99 |
| NBR O-ring kit | Includes 12×3, 13×3, 14×2.5, 16×2 | Tire | To buy | $5.99 |
| Dupont jumper kit | Male/female assortment | Breadboard wiring | To buy | $5.97 |
| 400-point breadboard, 3-pack | Half-size breadboard | Prototype wiring | To buy | $6.59 |
| 5 V USB adapter, 2-pack | 5 V 2 A | Charge the pack; wall DevKit supply | To buy | $6.99 |
| 8 in plant saucer, 6-pack | Plastic saucer | Drip tray | To buy | $8.99 |
| BH1750, 3-pack | I2C light sensor | Optional v1 | Bought, unused in v0 | $8.09 |
| 10 kΩ resistor | 1/4 W | Optional hall pull-up | Optional | ~$0 |

Original motion cart: **$69.59**. Battery add-on, rough: **$35**. Field to-buy without BH1750: about **$105**. With BH1750: about **$113**.

Full design notes: [WHITEPAPER.md](WHITEPAPER.md).
