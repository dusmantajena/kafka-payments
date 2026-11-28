package com.dj.payment.config;

import com.dj.payment.entity.Account;
import com.dj.payment.repository.AccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * Seeds demo accounts on first start.
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final AccountRepository accountRepository;

    public DataSeeder(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    @Override
    public void run(String... args) {
        if (accountRepository.count() > 0) {
            return;
        }
        accountRepository.saveAll(List.of(
                new Account("ACC-1001", "Dusmanta Jena", new BigDecimal("5000.00"), "GBP"),
                new Account("ACC-1002", "Jane Smith", new BigDecimal("1200.00"), "GBP"),
                new Account("ACC-1003", "Raj Patel", new BigDecimal("300.00"), "GBP")
        ));
        log.info("Seeded demo accounts ACC-1001, ACC-1002, ACC-1003");
    }
}
