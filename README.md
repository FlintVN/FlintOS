# FlintOS

FlintOS is a lightweight Java platform for microcontrollers. Rather than being an OS built from scratch, it runs on top of an existing multitasking kernel such as FreeRTOS, or any other kernel through a small porting layer (threads, file I/O, system APIs).

On top of that kernel, FlintOS provides:

- [FlintJVM](https://github.com/FlintVN/FlintJVM), a lightweight Java Virtual Machine
- Java class libraries and system APIs (FlintUI toolkit, media, networking, file system...), plus J2ME / MIDP support (`javax.microedition.*`)
- Hardware and resource management (display, touch, audio, Wi-Fi, storage...)
- Process management: each app runs in its own FlintJVM instance, so Java apps can run independently of each other
- On-device Java debugging (e.g. over USB CDC on ES3C28P)

## Architecture

![FlintOS Architecture](docs/architecture.svg)

On ES3C28P, the board port implements the HAL with ILI9341 (display), FT6336 (touch) and ES8311 (audio) drivers, and the system API with FreeRTOS, FatFS and lwIP. Porting FlintOS to a new board mainly means implementing this layer.

## Repository layout

| Path          | Description                                                                                                   |
| ------------- | ------------------------------------------------------------------------------------------------------------- |
| `boards/`   | Board ports (ESP-IDF projects), currently `ES3C28P`                                                         |
| `flintos/`  | FlintOS: core services (`core/`), HAL (`hal/`), Java libraries (`java/`), native bindings (`native/`) |
| `flintjvm/` | FlintJVM (submodule)                                                                                          |
| `flintjdk/` | FlintJDK class library (submodule)                                                                            |
| `comp/`     | Third-party components (`minimp3`)                                                                          |
| `files/`    | Root file system flashed to the device (system apps, libs, fonts)                                             |
| `sdk/`      | Libraries for developing FlintOS apps                                                                         |

## Supported hardware

**ES3C28P**: ESP32-S3 (16 MB flash, PSRAM), 2.8" 240×320 ILI9341 display, FT6336 touch, ES8311 audio codec.

## Getting started

### Requirements

- [ESP-IDF](https://docs.espressif.com/projects/esp-idf/) v6.0 or later

### Clone

```sh
git clone --recursive https://github.com/FlintVN/FlintOS.git
```

## License

[MIT](LICENSE) © 2026 FlintVN
