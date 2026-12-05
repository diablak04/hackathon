/*
 * Termometr huba domowego: ESP32 + czujnik temperatury.
 * Co 30 s mierzy temperature (i wilgotnosc, jesli czujnik ja ma) i wysyla do backendu huba:
 *   POST {HUB_URL}/api/v1/sensors/readings   naglowek X-Sensor-Key: {SENSOR_KEY}
 * Hub pokazuje odczyt na ekranie, AI odpowiada na "ile jest stopni w domu?",
 * a automatyzacje typu "gdy spadnie ponizej 20 stopni, wlacz ogrzewanie" reaguja same.
 *
 * Ustawienia sieci i klucz: skopiuj secrets.example.h jako secrets.h i uzupelnij.
 */
#include <WiFi.h>
#include <HTTPClient.h>
#include "secrets.h"

// ===== 1. WYBIERZ CZUJNIK (zostaw odkomentowany dokladnie jeden) =====
#define SENSOR_DHT22      // DHT22 / AM2302 (temperatura + wilgotnosc)
// #define SENSOR_DHT11   // DHT11 (temperatura + wilgotnosc, mniej dokladny)
// #define SENSOR_DS18B20 // DS18B20 (sama temperatura, czesto w wodoodpornej sondzie)
// #define SENSOR_BME280  // BME280 na I2C (SDA = GPIO21, SCL = GPIO22)
// #define SENSOR_LM35    // LM35 analogowy (wyjscie na pin ADC, np. GPIO34)

// ===== 2. POLACZENIE I OPIS =====
#define SENSOR_PIN 4                    // pin danych (DHT, DS18B20) albo ADC (LM35); BME280 ignoruje
const char* SENSOR_ID = "esp1";         // litery, cyfry, - _
const char* ROOM = "Salon";             // pokoj - tak jak w hubie
const unsigned long INTERVAL_MS = 30000;

#if defined(SENSOR_DHT22) || defined(SENSOR_DHT11)
  #include <DHT.h>                      // biblioteka "DHT sensor library" (Adafruit)
  #ifdef SENSOR_DHT22
    DHT dht(SENSOR_PIN, DHT22);
  #else
    DHT dht(SENSOR_PIN, DHT11);
  #endif
#elif defined(SENSOR_DS18B20)
  #include <OneWire.h>                  // biblioteki "OneWire" i "DallasTemperature"
  #include <DallasTemperature.h>
  OneWire oneWire(SENSOR_PIN);
  DallasTemperature ds(&oneWire);
#elif defined(SENSOR_BME280)
  #include <Wire.h>
  #include <Adafruit_BME280.h>          // biblioteka "Adafruit BME280"
  Adafruit_BME280 bme;
#elif defined(SENSOR_LM35)
  // bez bibliotek
#else
  #error "Wybierz czujnik: odkomentuj jedna linie #define SENSOR_..."
#endif

void setupSensor() {
#if defined(SENSOR_DHT22) || defined(SENSOR_DHT11)
  dht.begin();
#elif defined(SENSOR_DS18B20)
  ds.begin();
#elif defined(SENSOR_BME280)
  if (!bme.begin(0x76) && !bme.begin(0x77)) Serial.println("Nie widze BME280 - sprawdz SDA/SCL i zasilanie 3.3V");
#elif defined(SENSOR_LM35)
  analogSetPinAttenuation(SENSOR_PIN, ADC_11db);
#endif
}

/** Zwraca false, gdy odczyt sie nie udal. Wilgotnosc = NAN, gdy czujnik jej nie mierzy. */
bool readSensor(float& temp, float& hum) {
  hum = NAN;
#if defined(SENSOR_DHT22) || defined(SENSOR_DHT11)
  temp = dht.readTemperature();
  hum = dht.readHumidity();
#elif defined(SENSOR_DS18B20)
  ds.requestTemperatures();
  temp = ds.getTempCByIndex(0);
  if (temp == DEVICE_DISCONNECTED_C) return false;
#elif defined(SENSOR_BME280)
  temp = bme.readTemperature();
  hum = bme.readHumidity();
#elif defined(SENSOR_LM35)
  uint32_t mv = 0;
  for (int i = 0; i < 16; i++) mv += analogReadMilliVolts(SENSOR_PIN);
  temp = (mv / 16.0f) / 10.0f;           // LM35: 10 mV na stopien
#endif
  return !isnan(temp) && temp > -40 && temp < 85;
}

void connectWifi() {
  if (WiFi.status() == WL_CONNECTED) return;
  Serial.printf("Lacze z Wi-Fi %s", WIFI_SSID);
  WiFi.mode(WIFI_STA);
  WiFi.begin(WIFI_SSID, WIFI_PASS);
  for (int i = 0; i < 40 && WiFi.status() != WL_CONNECTED; i++) {
    delay(500);
    Serial.print(".");
  }
  Serial.println(WiFi.status() == WL_CONNECTED ? " OK, IP " + WiFi.localIP().toString() : " nie udalo sie");
}

void sendReading(float temp, float hum) {
  char body[160];
  if (isnan(hum)) {
    snprintf(body, sizeof body, "{\"sensorId\":\"%s\",\"room\":\"%s\",\"temperature\":%.1f}", SENSOR_ID, ROOM, temp);
  } else {
    snprintf(body, sizeof body, "{\"sensorId\":\"%s\",\"room\":\"%s\",\"temperature\":%.1f,\"humidity\":%.0f}",
             SENSOR_ID, ROOM, temp, hum);
  }
  HTTPClient http;
  http.setTimeout(5000);
  http.begin(String(HUB_URL) + "/api/v1/sensors/readings");
  http.addHeader("Content-Type", "application/json");
  http.addHeader("X-Sensor-Key", SENSOR_KEY);
  int code = http.POST(body);
  Serial.printf("%s -> %d%s\n", body, code,
                code == 200 ? "" : code == 401 ? " (zly SENSOR_KEY)" : code < 0 ? " (brak polaczenia z hubem - sprawdz HUB_URL)" : "");
  http.end();
}

void setup() {
  Serial.begin(115200);
  delay(300);
  Serial.println("\nTermometr huba");
  setupSensor();
  connectWifi();
}

void loop() {
  static unsigned long last = 0;
  if (last == 0 || millis() - last >= INTERVAL_MS) {
    last = millis();
    connectWifi();
    float t, h;
    if (!readSensor(t, h)) {
      Serial.println("Blad odczytu czujnika - sprawdz podlaczenie i wybrany typ (#define SENSOR_...)");
    } else if (WiFi.status() == WL_CONNECTED) {
      sendReading(t, h);
    }
  }
  delay(100);
}
