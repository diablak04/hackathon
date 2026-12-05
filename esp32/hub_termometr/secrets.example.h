// Skopiuj jako secrets.h (ten plik nie trafia do gita) i uzupelnij.
#pragma once
#define WIFI_SSID  "nazwa-wifi"
#define WIFI_PASS  "haslo-wifi"
// Adres backendu huba w sieci domowej (komputer/serwer z backendem), port 8080. ESP32 musi byc w tej samej sieci.
#define HUB_URL    "http://192.168.1.50:8080"
// Ten sam klucz co SENSOR_KEY w Backend/.env
#define SENSOR_KEY "wklej-klucz"
