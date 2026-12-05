# ESP32 – termometr huba

ESP32 co 30 s wysyła temperaturę (i wilgotność) do backendu huba. Hub pokazuje ją na ekranie, AI odpowiada na
„Hej Dom, ile jest stopni w domu?”, a automatyzacje typu „gdy temperatura spadnie poniżej 20 stopni, włącz
ogrzewanie” reagują same.

## Wgranie (Arduino IDE)
1. **Płytka:** Plik → Preferencje → „Dodatkowe adresy URL menedżera płytek”:
   `https://espressif.github.io/arduino-esp32/package_esp32_index.json`, potem Narzędzia → Płytka → Menedżer płytek → zainstaluj **esp32** (Espressif).
2. **Biblioteki** (Szkic → Dołącz bibliotekę → Zarządzaj bibliotekami) – tylko dla swojego czujnika:
   - DHT11/DHT22: **DHT sensor library** (Adafruit) + **Adafruit Unified Sensor**
   - DS18B20: **OneWire** + **DallasTemperature**
   - BME280: **Adafruit BME280 Library**
3. Otwórz `hub_termometr/hub_termometr.ino`. Na górze zostaw odkomentowany swój czujnik (`#define SENSOR_...`) i ustaw `SENSOR_PIN`.
4. Skopiuj `secrets.example.h` jako `secrets.h` w tym samym folderze i wpisz: Wi‑Fi, adres backendu (`HUB_URL`) i `SENSOR_KEY` z `Backend/.env`.
5. Narzędzia → Płytka: **ESP32 Dev Module**, wybierz port COM, **Wgraj**.
6. Monitor portu szeregowego (115200): powinno być `... -> 200`.

## Podłączenie
| Czujnik | VCC | GND | Dane |
|---|---|---|---|
| **KY-028** / KY-013 (NTC, piny A0 G + D0) | **+** → 3V3 | **G** → GND | **A0** → GPIO34 (`SENSOR_NTC`, D0 niepodłączony) |
| DHT11 / DHT22 (moduł z 3 pinami) | 3V3 | GND | GPIO4 |
| DS18B20 | 3V3 | GND | GPIO4 + rezystor 4,7 kΩ między danymi a 3V3 (moduły na płytce zwykle go mają) |
| BME280 | 3V3 | GND | SDA → GPIO21, SCL → GPIO22 |
| LM35 | 5V | GND | wyjście → GPIO34 (`SENSOR_PIN 34`) |

## Kody w monitorze
- `200` – OK
- `401` – zły `SENSOR_KEY`
- `503` – backend nie ma `SENSOR_KEY` w `.env`
- `-1` – ESP32 nie dosięga backendu (zły `HUB_URL`, inna sieć, zapora na porcie 8080)
