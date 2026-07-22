#!/usr/bin/env python3
"""
IndustrialSense Meter Gateway

Reads fabric length measurements from a serial-port connected meter and
forwards them to the IndustrialSense sensor-api as sensor readings.

Default configuration targets a BTSR IS3F/MTC-style metric counter
connected through an FTDI USB-RS232 adapter (e.g. Assmann DA-70156).
The IS3F/MTC is a yarn meter-counter used on winding/copsing/texturing
machines; it reports collected yarn length in meters over a simple
RS232 ASCII stream.

When the physical meter arrives, verify:
  - SERIAL_PORT, SERIAL_BAUD, parity/stopbits in .env
  - parse_meter_value() matches the meter's actual output format
  - POLL_INTERVAL_SECONDS if the meter sends data continuously or on events

The gateway handles authentication, sensor auto-registration, and graceful
shutdown on SIGTERM/SIGINT.
"""

import logging
import os
import signal
import sys
import time
from dataclasses import dataclass
from typing import Optional

import requests
import serial
from dotenv import load_dotenv

load_dotenv()

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(message)s",
)
log = logging.getLogger("meter-gateway")


@dataclass(frozen=True)
class Config:
    serial_port: str
    serial_baud: int
    serial_bytesize: int
    serial_parity: str
    serial_stopbits: float
    poll_interval_seconds: float
    api_base_url: str
    api_username: str
    api_password: str
    sensor_id: Optional[int]
    sensor_name: str
    sensor_type: str
    sensor_location: str
    sensor_unit: str

    @classmethod
    def from_env(cls) -> "Config":
        return cls(
            serial_port=os.getenv("SERIAL_PORT", "COM1"),
            serial_baud=int(os.getenv("SERIAL_BAUD", "9600")),
            serial_bytesize=int(os.getenv("SERIAL_BYTESIZE", "8")),
            serial_parity=os.getenv("SERIAL_PARITY", "N"),
            serial_stopbits=float(os.getenv("SERIAL_STOPBITS", "1")),
            poll_interval_seconds=float(os.getenv("POLL_INTERVAL_SECONDS", "5")),
            api_base_url=os.getenv("API_BASE_URL", "http://sensor-api:8081").rstrip("/"),
            api_username=os.getenv("API_USERNAME", "admin"),
            api_password=os.getenv("API_PASSWORD", "admin123"),
            sensor_id=int(os.getenv("SENSOR_ID")) if os.getenv("SENSOR_ID") else None,
            sensor_name=os.getenv("SENSOR_NAME", "IS3F-MTC-Weaving-Line-A"),
            sensor_type=os.getenv("SENSOR_TYPE", "FABRIC_LENGTH"),
            sensor_location=os.getenv("SENSOR_LOCATION", "Weaving Line A"),
            sensor_unit=os.getenv("SENSOR_UNIT", "m"),
        )


class ApiClient:
    def __init__(self, config: Config):
        self.config = config
        self.token: Optional[str] = None
        self.session = requests.Session()
        self.session.headers.update({"Content-Type": "application/json"})

    def authenticate(self) -> None:
        url = f"{self.config.api_base_url}/api/auth/login"
        payload = {"username": self.config.api_username, "password": self.config.api_password}
        try:
            response = self.session.post(url, json=payload, timeout=10)
            response.raise_for_status()
            data = response.json()
            if data.get("success") and data.get("data"):
                self.token = data["data"]["token"]
                self.session.headers.update({"Authorization": f"Bearer {self.token}"})
                log.info("Authenticated with sensor-api")
            else:
                raise RuntimeError(f"Unexpected login response: {data}")
        except Exception as ex:
            log.error("Authentication failed: %s", ex)
            raise

    def ensure_sensor(self) -> int:
        if self.config.sensor_id is not None:
            return self.config.sensor_id

        log.info("No SENSOR_ID configured; registering new sensor '%s'", self.config.sensor_name)
        url = f"{self.config.api_base_url}/api/sensors"
        payload = {
            "name": self.config.sensor_name,
            "type": self.config.sensor_type,
            "location": self.config.sensor_location,
            "unit": self.config.sensor_unit,
        }
        response = self.session.post(url, json=payload, timeout=10)
        if response.status_code == 400 and "already exists" in response.text:
            log.info("Sensor '%s' already exists; looking up existing ID", self.config.sensor_name)
            list_response = self.session.get(url, params={"size": 100}, timeout=10)
            list_response.raise_for_status()
            page = list_response.json().get("data", {})
            for sensor in page.get("content", []):
                if sensor.get("name") == self.config.sensor_name:
                    return sensor["id"]
            raise RuntimeError("Sensor exists but could not be found in list")

        response.raise_for_status()
        sensor_id = response.json()["data"]["id"]
        log.info("Registered new sensor with ID %s", sensor_id)
        return sensor_id

    def submit_reading(self, sensor_id: int, value: float) -> None:
        url = f"{self.config.api_base_url}/api/sensors/{sensor_id}/readings"
        payload = {"value": value}
        response = self.session.post(url, json=payload, timeout=10)
        response.raise_for_status()
        log.info("Submitted reading: sensor=%s value=%s", sensor_id, value)


def parse_meter_value(raw_line: bytes) -> Optional[float]:
    """
    Parse a raw serial line into a numeric meter value.

    Default parser targets a BTSR IS3F/MTC-style metric counter that emits
    collected length in meters as an ASCII line. Common real formats:
      - Plain float: b"123.45\\r\\n"
      - Prefixed:    b"M:123.45\\r\\n" or b"L=123.45\\r\\n"
      - CSV:         b"123.45,OK\\r\\n"
      - IS3F/MTC-ish: b"MTC 123.45 m\\r\\n"

    The parser extracts the first valid floating-point number it finds.
    """
    try:
        text = raw_line.decode("ascii", errors="ignore").strip()
        if not text:
            return None

        # Strip known prefixes/labels so the first number is the length.
        lowered = text.lower()
        for prefix in ("mtc", "m:", "l=", "len", "length", "meter", "meters"):
            if lowered.startswith(prefix):
                text = text[len(prefix):].strip()
                break

        # Extract the first floating-point token.
        import re
        match = re.search(r"[-+]?\d*\.?\d+", text)
        if not match:
            return None
        return float(match.group(0))
    except ValueError:
        log.warning("Could not parse meter value from: %r", raw_line)
        return None


def open_serial(config: Config) -> serial.Serial:
    parity = config.serial_parity.upper()
    parity_map = {"N": serial.PARITY_NONE, "E": serial.PARITY_EVEN, "O": serial.PARITY_ODD}
    return serial.Serial(
        port=config.serial_port,
        baudrate=config.serial_baud,
        bytesize=config.serial_bytesize,
        parity=parity_map.get(parity, serial.PARITY_NONE),
        stopbits=config.serial_stopbits,
        timeout=1,
    )


def run_event_loop(config: Config, api: ApiClient, sensor_id: int) -> None:
    shutdown_requested = False

    def handle_signal(signum, frame):
        nonlocal shutdown_requested
        log.info("Received signal %s, shutting down gracefully...", signum)
        shutdown_requested = True

    signal.signal(signal.SIGINT, handle_signal)
    signal.signal(signal.SIGTERM, handle_signal)

    try:
        with open_serial(config) as ser:
            log.info("Opened serial port %s at %s baud", config.serial_port, config.serial_baud)
            last_sent: Optional[float] = None
            while not shutdown_requested:
                line = ser.readline()
                if not line:
                    if config.poll_interval_seconds > 0:
                        time.sleep(config.poll_interval_seconds)
                    continue

                value = parse_meter_value(line)
                if value is None:
                    continue

                # Avoid sending duplicate consecutive values when polling.
                if value == last_sent:
                    continue
                last_sent = value

                try:
                    api.submit_reading(sensor_id, value)
                except requests.HTTPError as ex:
                    if ex.response.status_code == 401:
                        log.warning("Token expired; re-authenticating")
                        api.authenticate()
                        api.submit_reading(sensor_id, value)
                    else:
                        raise
    except serial.SerialException as ex:
        log.error("Serial port error: %s", ex)
        sys.exit(1)


def main() -> None:
    config = Config.from_env()
    api = ApiClient(config)
    api.authenticate()
    sensor_id = api.ensure_sensor()
    log.info("Forwarding readings to sensor ID %s", sensor_id)
    run_event_loop(config, api, sensor_id)


if __name__ == "__main__":
    main()
