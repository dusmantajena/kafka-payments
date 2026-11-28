package com.dj.payment.service;

import com.dj.payment.dto.PaymentRequest;
import com.dj.payment.dto.PaymentResponse;
import com.dj.payment.entity.Account;
import com.dj.payment.entity.Payment;
import com.dj.payment.event.PaymentEvent;
import com.dj.payment.event.PaymentInitiatedApplicationEvent;
import com.dj.payment.exception.AccountNotFoundException;
import com.dj.payment.exception.CurrencyMismatchException;
import com.dj.payment.exception.InsufficientFundsException;
import com.dj.payment.exception.PaymentNotFoundException;
import com.dj.payment.repository.AccountRepository;
import com.dj.payment.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final AccountRepository accountRepository;
    private final PaymentRepository paymentRepository;
    private final ApplicationEventPublisher eventPublisher;

    public PaymentService(AccountRepository accountRepository,
                          PaymentRepository paymentRepository,
                          ApplicationEventPublisher eventPublisher) {
        this.accountRepository = accountRepository;
        this.paymentRepository = paymentRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public PaymentResponse initiate(PaymentRequest request, String correlationId) {
        Account account = accountRepository.findByIdForUpdate(request.accountId())
                .orElseThrow(() -> new AccountNotFoundException(request.accountId()));

        if (!account.getCurrency().equals(request.currency())) {
            throw new CurrencyMismatchException(account.getCurrency(), request.currency());
        }
        if (!account.hasSufficientFunds(request.amount())) {
            throw new InsufficientFundsException(account.getAccountId(), request.amount());
        }

        // Reserve funds now; Phase 2 fraud decision will confirm (APPROVED) or hold (FLAGGED)
        account.debit(request.amount());

        Payment payment = paymentRepository.save(new Payment(
                request.accountId(), request.amount(), request.currency(), request.merchant(), correlationId));

        log.debug("Payment {} saved for {} amount {} {}", payment.getPaymentId(),
                payment.getAccountId(), payment.getAmount(), payment.getCurrency());

        // Delivered to the Kafka producer only after this transaction commits
        eventPublisher.publishEvent(new PaymentInitiatedApplicationEvent(PaymentEvent.initiated(payment), correlationId));

        return PaymentResponse.from(payment);
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(UUID paymentId) {
        return paymentRepository.findById(paymentId)
                .map(PaymentResponse::from)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }
}
