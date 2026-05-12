package com.industrialsense.config;

import com.industrialsense.model.AnomalyRule;
import com.industrialsense.model.Sensor;
import com.industrialsense.model.SensorType;
import com.industrialsense.model.Severity;
import com.industrialsense.repository.AnomalyRuleRepository;
import com.industrialsense.repository.SensorRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@RequiredArgsConstructor
@Slf4j
public class SensorDataInitializer {

    private final SensorRepository sensorRepository;
    private final AnomalyRuleRepository ruleRepository;

    @Bean
    @Profile("!test")
    public CommandLineRunner initDatabase() {
        return args -> {
            if (sensorRepository.count() > 0) return;

            log.info("Dokuma fabrikasi sensoerleri ve anomali kurallari yuekleniyor...");

            // Dokuma Salonu A - Tezgah 1, 2, 3
            createSensor("SICAKLIK-TEZGAH-A1", SensorType.TEMPERATURE, "Dokuma Salonu A - Tezgah 1", "C",
                    16.0, 42.0, Severity.HIGH);
            createSensor("SICAKLIK-TEZGAH-A2", SensorType.TEMPERATURE, "Dokuma Salonu A - Tezgah 2", "C",
                    16.0, 42.0, Severity.HIGH);
            createSensor("SICAKLIK-TEZGAH-A3", SensorType.TEMPERATURE, "Dokuma Salonu A - Tezgah 3", "C",
                    16.0, 42.0, Severity.HIGH);

            createSensor("TITRESIM-TEZGAH-A1", SensorType.VIBRATION, "Dokuma Salonu A - Tezgah 1", "mm/s",
                    0.0, 2.5, Severity.MEDIUM);
            createSensor("TITRESIM-TEZGAH-A2", SensorType.VIBRATION, "Dokuma Salonu A - Tezgah 2", "mm/s",
                    0.0, 2.5, Severity.MEDIUM);
            createSensor("TITRESIM-TEZGAH-A3", SensorType.VIBRATION, "Dokuma Salonu A - Tezgah 3", "mm/s",
                    0.0, 2.5, Severity.MEDIUM);

            createSensor("DEVIR-TEZGAH-A1", SensorType.RPM, "Dokuma Salonu A - Tezgah 1", "dev/dak",
                    350.0, 750.0, Severity.MEDIUM);
            createSensor("DEVIR-TEZGAH-A2", SensorType.RPM, "Dokuma Salonu A - Tezgah 2", "dev/dak",
                    350.0, 750.0, Severity.MEDIUM);
            createSensor("DEVIR-TEZGAH-A3", SensorType.RPM, "Dokuma Salonu A - Tezgah 3", "dev/dak",
                    350.0, 750.0, Severity.MEDIUM);

            // Iplik Gerilimi - Hazirlik Bolumu
            createSensor("GERILIM-IPLIK-H1", SensorType.THREAD_TENSION, "Hazirlik Bolumu - Cozgu 1", "cN",
                    80.0, 180.0, Severity.HIGH);
            createSensor("GERILIM-IPLIK-H2", SensorType.THREAD_TENSION, "Hazirlik Bolumu - Cozgu 2", "cN",
                    80.0, 180.0, Severity.HIGH);

            // Nem - Salon geneli (iplik kalitesi icin kritik)
            createSensor("NEM-SALON-A", SensorType.HUMIDITY, "Dokuma Salonu A", "% RH",
                    55.0, 80.0, Severity.HIGH);
            createSensor("NEM-SALON-B", SensorType.HUMIDITY, "Dokuma Salonu B", "% RH",
                    55.0, 80.0, Severity.HIGH);

            // Guc Tuketimi - Ana Pano
            createSensor("GUC-ANA-PANO", SensorType.POWER_CONSUMPTION, "Elektrik Odasi - Ana Pano", "kW",
                    5.0, 120.0, Severity.MEDIUM);

            log.info("Dokuma fabrikasi verileri yueklendi - {} sensor aktif.", sensorRepository.count());
        };
    }

    private void createSensor(String name, SensorType type, String location, String unit,
                               double min, double max, Severity severity) {
        Sensor sensor = sensorRepository.save(Sensor.builder()
                .name(name).type(type).location(location).unit(unit).build());
        ruleRepository.save(AnomalyRule.builder()
                .sensor(sensor).minThreshold(min).maxThreshold(max).severity(severity).build());
    }
}
