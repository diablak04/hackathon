"""Przekaznik dla ESP32: laptop robi hotspot "HubDom" (2,4 GHz), ESP32 wysyla odczyty na 192.168.137.1:8080,
a ten skrypt przekazuje polaczenia do backendu na serwerze przez Tailscale (ESP32 nie umie Tailscale).
Slucha TYLKO na adresie hotspotu - z innych sieci (np. Wi-Fi hackathonu) nie jest widoczny.

    python deploy/esp-relay.py [serwer:port] [adres_hotspotu]
"""
import asyncio
import sys

TARGET = sys.argv[1] if len(sys.argv) > 1 else "100.79.75.6:8080"
LISTEN = sys.argv[2] if len(sys.argv) > 2 else "192.168.137.1"
PORT = 8080


async def pipe(reader, writer):
    try:
        while data := await reader.read(65536):
            writer.write(data)
            await writer.drain()
    except Exception:  # noqa: BLE001 - zerwane polaczenie
        pass
    finally:
        writer.close()


async def handle(client_r, client_w):
    host, port = TARGET.rsplit(":", 1)
    try:
        server_r, server_w = await asyncio.wait_for(asyncio.open_connection(host, int(port)), 10)
    except Exception as e:  # noqa: BLE001
        print(f"brak polaczenia z serwerem {TARGET}: {e}", flush=True)
        client_w.close()
        return
    await asyncio.gather(pipe(client_r, server_w), pipe(server_r, client_w))


async def main():
    while True:
        try:
            srv = await asyncio.start_server(handle, LISTEN, PORT)
            print(f"Przekaznik ESP32: {LISTEN}:{PORT} -> {TARGET}", flush=True)
            async with srv:
                await srv.serve_forever()
        except OSError as e:
            print(f"czekam na hotspot ({LISTEN} niedostepny: {e.strerror}) - ponawiam za 5 s", flush=True)
            await asyncio.sleep(5)


asyncio.run(main())
