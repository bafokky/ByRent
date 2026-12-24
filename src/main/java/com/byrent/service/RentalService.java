package com.byrent.service;

import com.byrent.config.ApplicationConfig;
import com.byrent.model.Bicycle;
import com.byrent.model.Customer;
import com.byrent.model.Rental;
import com.byrent.repository.RentalRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class RentalService {
    private static final Logger LOGGER = LoggerFactory.getLogger(RentalService.class);
    private static final int DEFAULT_RENTAL_HOURS = 1;

    private final RentalRepository rentalRepository;
    private final ApplicationConfig config;
    private final AtomicInteger activeRentalsCount = new AtomicInteger(0);

    private final Counter totalOperationsCounter;
    private final Counter successOperationsCounter;
    private final Counter errorOperationsCounter;

    private final Counter bicycleAlreadyRentedCounter;
    private final Counter bicycleInMaintenanceCounter;
    private final Counter configLimitExceededCounter;

    public RentalService(RentalRepository rentalRepository, MeterRegistry registry) {
        this(rentalRepository, registry, ApplicationConfig.loadFromSystem());
    }

    public RentalService(
            RentalRepository rentalRepository,
            MeterRegistry registry,
            ApplicationConfig config) {
        this.rentalRepository = Objects.requireNonNull(
                rentalRepository, "rentalRepository must not be null");
        Objects.requireNonNull(registry, "registry must not be null");
        this.config = Objects.requireNonNull(config, "config must not be null");

        this.totalOperationsCounter = registry.counter("application_operations_total");
        this.successOperationsCounter = registry.counter("application_operations_success_total");
        this.errorOperationsCounter = registry.counter("application_operations_error_total");

        this.bicycleAlreadyRentedCounter =
                registry.counter("application_errors_bicycle_already_rented_total");
        this.bicycleInMaintenanceCounter =
                registry.counter("application_errors_bicycle_in_maintenance_total");
        this.configLimitExceededCounter =
                registry.counter("application_errors_config_limit_exceeded_total");
    }

    public Rental createRental(String rentalId, Customer customer, Bicycle bicycle) {
        return createRental(rentalId, customer, bicycle, DEFAULT_RENTAL_HOURS);
    }

    public Rental createRental(
            String rentalId, Customer customer, Bicycle bicycle, int rentalHours) {
        totalOperationsCounter.increment();
        LOGGER.info(
                "Request to create a rental. ID: {}, Client: {}, Hours: {}, Env: {}",
                rentalId,
                customer.getName(),
                rentalHours,
                config.getEnvironment());

        try {
            validateRentalDuration(rentalHours);
            validateBicycleAndCapacity(bicycle, activeRentalsCount.get());

            bicycle.setStatus(Bicycle.STATUS_RENTED);
            Rental rental = new Rental(rentalId, customer, bicycle);
            rentalRepository.save(rental);
            activeRentalsCount.incrementAndGet();
            LOGGER.info("Rental successfully created. ID: {}", rentalId);
            successOperationsCounter.increment();
            return rental;
        } catch (IllegalArgumentException | IllegalStateException e) {
            errorOperationsCounter.increment();
            throw e;
        } catch (Exception e) {
            LOGGER.error("Error while saving rental with ID: {}", rentalId, e);
            errorOperationsCounter.increment();
            throw e;
        }
    }

    private void validateRentalDuration(int rentalHours) {
        if (rentalHours <= 0 || rentalHours > config.getMaxRentalHours()) {
            LOGGER.warn(
                    "Declined. Invalid rental duration: {}h (max: {}h, env: {}).",
                    rentalHours,
                    config.getMaxRentalHours(),
                    config.getEnvironment());
            configLimitExceededCounter.increment();
            throw new IllegalArgumentException(
                    "Invalid rental duration: "
                            + rentalHours
                            + " (max: "
                            + config.getMaxRentalHours()
                            + ")");
        }
    }

    private void validateBicycleAndCapacity(Bicycle bicycle, int currentActive) {
        if (Bicycle.STATUS_RENTED.equals(bicycle.getStatus())) {
            LOGGER.warn("Declined. Bicycle {} is already rented.", bicycle.getId());
            bicycleAlreadyRentedCounter.increment();
            throw new IllegalStateException("Velosiped uzhe arendovan.");
        }
        if (Bicycle.STATUS_IN_MAINTENANCE.equals(bicycle.getStatus())) {
            LOGGER.warn("Declined. Bicycle {} is undergoing maintenance.", bicycle.getId());
            bicycleInMaintenanceCounter.increment();
            throw new IllegalStateException("Velosiped nahoditsya na obsluzhivanii.");
        }
        if (currentActive >= config.getMaxAvailableBicycles()) {
            LOGGER.warn(
                    "Declined. Max available bicycles limit reached: {}/{} (env: {}).",
                    currentActive,
                    config.getMaxAvailableBicycles(),
                    config.getEnvironment());
            configLimitExceededCounter.increment();
            throw new IllegalStateException(
                    "Dostignut limit aktivnyh arend dlya okruzheniya "
                            + config.getEnvironment());
        }
    }
}
