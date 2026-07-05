#!/usr/bin/env python3
"""Generate ESP32 secrets.h from root .env file."""

from pathlib import Path


def load_env(path: Path) -> dict[str, str]:
    env: dict[str, str] = {}
    if not path.exists():
        raise FileNotFoundError(
            f"Missing {path}. Copy .env.example to .env and fill in your values."
        )

    for raw_line in path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        env[key.strip()] = value.strip().strip('"').strip("'")
    return env


def c_string(value: str) -> str:
    return value.replace("\\", "\\\\").replace('"', '\\"')


def main() -> None:
    root = Path(__file__).resolve().parents[1]
    env_path = root / ".env"
    out_path = root / "esp32-firmware" / "FishFeederMain" / "secrets.h"

    env = load_env(env_path)
    required = [
        "WIFI_SSID",
        "WIFI_PASSWORD",
        "MQTT_BROKER",
        "MQTT_PORT",
        "MQTT_TOPIC_PREFIX",
        "MQTT_DEVICE_ID",
    ]
    missing = [key for key in required if not env.get(key)]
    if missing:
        raise SystemExit(f"Missing keys in .env: {', '.join(missing)}")

    port = int(env["MQTT_PORT"])

    content = f"""#pragma once
// Auto-generated from .env — do not edit manually.
// Regenerate: python scripts/generate_secrets.py

static const char WIFI_SSID[] = "{c_string(env['WIFI_SSID'])}";
static const char WIFI_PASSWORD[] = "{c_string(env['WIFI_PASSWORD'])}";
static const char MQTT_BROKER[] = "{c_string(env['MQTT_BROKER'])}";
static const int MQTT_PORT = {port};
static const char MQTT_TOPIC_PREFIX[] = "{c_string(env['MQTT_TOPIC_PREFIX'])}";
static const char MQTT_DEVICE_ID[] = "{c_string(env['MQTT_DEVICE_ID'])}";
"""

    out_path.write_text(content, encoding="utf-8")
    print(f"Wrote {out_path}")


if __name__ == "__main__":
    main()
