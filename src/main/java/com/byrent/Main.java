package com.byrent;

import com.byrent.config.ApplicationConfig;
import com.byrent.model.Bicycle;
import com.byrent.model.Customer;
import com.byrent.model.Rental;
import com.byrent.repository.InMemoryRentalRepository;
import com.byrent.repository.RentalRepository;
import com.byrent.service.RentalService;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

public class Main {

    private static final int DEFAULT_METRICS_PORT = 8081;
    private static final int HTTP_STATUS_OK = 200;
    private static final int DEFAULT_RENTAL_HOURS = 2;
    private static final int SHORT_RENTAL_HOURS = 1;
    private static final int EXCESSIVE_RENTAL_HOURS = 99;

    public static void main(String[] args) throws IOException {
        // Загружаем конфигурацию из -Dapp.config или переменной окружения APP_CONFIG
        ApplicationConfig config = ApplicationConfig.loadFromSystem();
        RentalRepository repository = new InMemoryRentalRepository();
        PrometheusMeterRegistry registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);

        // Передаём конфигурацию в сервис через конструктор
        RentalService rentalService = new RentalService(repository, registry, config);

        printConfigSummary(config);
        runRentalScenarios(rentalService);
        startMetricsServer(registry);
    }

    private static void printConfigSummary(ApplicationConfig config) {
        System.out.println(
                "Loaded config: env=" + config.getEnvironment()
                        + ", app=" + config.getAppName()
                        + ", maxBicycles=" + config.getMaxAvailableBicycles()
                        + ", maxRentalHours=" + config.getMaxRentalHours());
    }

    private static void runRentalScenarios(RentalService rentalService) {
        Customer customer1 = new Customer("C-001", "Leonova Polina", "+375299263712");
        Customer customer2 = new Customer("C-002", "Ivanov Ivan", "+375291112233");
        Customer customer3 = new Customer("C-003", "Sidorov Aleksey", "+375293334455");

        Bicycle bicycle1 = new Bicycle("B-001", "Giant Escape", Bicycle.STATUS_AVAILABLE);
        Bicycle bicycle2 = new Bicycle("B-002", "Trek Marlin", Bicycle.STATUS_AVAILABLE);
        Bicycle bicycle3 = new Bicycle("B-003", "Merida Big Nine", Bicycle.STATUS_AVAILABLE);
        Bicycle bicycle4 = new Bicycle("B-005", "Cube Aim", Bicycle.STATUS_AVAILABLE);
        Bicycle brokenBicycle = new Bicycle("B-004", "Stels Navigator", Bicycle.STATUS_IN_MAINTENANCE);

        tryCreateRental(rentalService, "R-100", customer1, bicycle1, DEFAULT_RENTAL_HOURS);
        tryCreateRental(rentalService, "R-101", customer2, bicycle2, DEFAULT_RENTAL_HOURS);
        tryCreateRental(rentalService, "R-102", customer3, bicycle3, DEFAULT_RENTAL_HOURS);

        // Проверка лимита длительности аренды из конфигурации
        try {
            System.out.println("Trying rental with excessive duration (" + EXCESSIVE_RENTAL_HOURS + "h)...");
            rentalService.createRental("R-105", customer1, bicycle4, EXCESSIVE_RENTAL_HOURS);
        } catch (IllegalArgumentException e) {
            System.out.println("Expected duration error: " + e.getMessage());
        }

        // Проверка ошибок состояния велосипеда
        try {
            System.out.println("Trying to rent already rented bicycle B-001...");
            rentalService.createRental("R-103", customer2, bicycle1, SHORT_RENTAL_HOURS);
        } catch (IllegalStateException e) {
            System.out.println("Expected error 1: " + e.getMessage());
        }

        try {
            System.out.println("Trying to rent bicycle in maintenance B-004...");
            rentalService.createRental("R-104", customer3, brokenBicycle, SHORT_RENTAL_HOURS);
        } catch (IllegalStateException e) {
            System.out.println("Expected error 2: " + e.getMessage());
        }
    }

    private static void tryCreateRental(
            RentalService rentalService,
            String rentalId,
            Customer customer,
            Bicycle bicycle,
            int hours) {
        try {
            Rental rental = rentalService.createRental(rentalId, customer, bicycle, hours);
            System.out.println(
                    "Created rental: " + rental.getId()
                            + " for " + rental.getCustomer().getName());
        } catch (RuntimeException e) {
            System.out.println("Rental " + rentalId + " rejected: " + e.getMessage());
        }
    }

    private static int resolveMetricsPort() {
        String portProp = System.getProperty("metrics.port");
        if (portProp != null && !portProp.isBlank()) {
            return Integer.parseInt(portProp.trim());
        }
        return DEFAULT_METRICS_PORT;
    }

    private static void startMetricsServer(PrometheusMeterRegistry registry) throws IOException {
        int port = resolveMetricsPort();
        // Запуск HTTP-сервера для отдачи метрик Prometheus
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/metrics", exchange -> {
            String response = registry.scrape();

            byte[] responseBytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders()
                    .set("Content-Type", "text/plain; version=0.0.4; charset=utf-8");
            exchange.sendResponseHeaders(HTTP_STATUS_OK, responseBytes.length);

            try (OutputStream os = exchange.getResponseBody()) {
                os.write(responseBytes);
            }
        });

        server.start();
        int actualPort = server.getAddress().getPort();

        System.out.println("\nServer running");
        System.out.println("Metrics available at: http://localhost:" + actualPort + "/metrics");

        if (Boolean.parseBoolean(System.getProperty("metrics.autostop", "false"))) {
            server.stop(0);
            System.out.println("Metrics server stopped (autostop enabled)");
        }
    }
}
