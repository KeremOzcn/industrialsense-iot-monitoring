package com.industrialsense.model;

/**
 * Represents the type of industrial sensor deployed in the factory.
 */
public enum SensorType {
    /** Sıcaklık — °C */
    TEMPERATURE,

    /** Nem oranı — %RH (iplik kalitesi için kritik) */
    HUMIDITY,

    /** Titreşim — mm/s (rulman ve mil sağlığı) */
    VIBRATION,

    /** İplik gerilimi — cN (kumaş yoğunluğu ve kopma riski) */
    THREAD_TENSION,

    /** Tezgah devir sayısı — dev/dak */
    RPM,

    /** Güç tüketimi — kW */
    POWER_CONSUMPTION,

    /** Kumaş/malzeme uzunluğu — m (dokuma tezgahlarından metre ölçer) */
    FABRIC_LENGTH
}
