package com.dj.payment.service;

import com.dj.payment.dto.PaymentRequest;
import com.dj.payment.dto.PaymentResponse;
import com.dj.payment.entity.Account;
import com.dj.payment.entity.Payment;
import com.dj.payment.entity.PaymentStatus;
import com.dj.payment.event.PaymentInitiatedApplicationEvent;
import com.dj.payment.exception.AccountNotFoundException;
import com.dj.payment.exception.CurrencyMismatchException;
import com.dj.payment.exception.InsufficientFundsException;
import com.dj.payment.exception.PaymentNotFoundException;
import com.dj.payment.repository.AccountRepository;
import com.dj.payment.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final String ACCOUNT_ID = "ACC-1001";
    private static final String CORRELATION_ID = "corr-1";

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private PaymentService service;
    private Account account;

    @BeforeEach
    void setUp() {
        service = new PaymentService(accountRepository, paymentRepository, eventPublisher);
        account = new Account(ACCOUNT_ID, "Jane Smith", new BigDecimal("100.00"), "GBP");
    }

    @Test
    void debitsAccountAndReturnsInitiatedPayment() {
        givenAccountExists();
        givenPaymentIsSaved();

        PaymentResponse response = service.initiate(request("30.50", "GBP"), CORRELATION_ID);

        assertThat(account.getBalance()).isEqualByComparingTo("69.50");
        assertThat(response.paymentId()).isNotNull();
        assertThat(response.accountId()).isEqualTo(ACCOUNT_ID);
        assertThat(response.amount()).isEqualByComparingTo("30.50");
        assertThat(response.status()).isEqualTo(PaymentStatus.INITIATED);
        assertThat(response.correlationId()).isEqualTo(CORRELATION_ID);
    }

    @Test
    void publishesEventForTheSavedPayment() {
        givenAccountExists();
        givenPaymentIsSaved();

        PaymentResponse response = service.initiate(request("30.50", "GBP"), CORRELATION_ID);

        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(published.capture());
        PaymentInitiatedApplicationEvent event = (PaymentInitiatedApplicationEvent) published.getValue();
        assertThat(event.correlationId()).isEqualTo(CORRELATION_ID);
        assertThat(event.payload().paymentId()).isEqualTo(response.paymentId());
        assertThat(event.payload().accountId()).isEqualTo(ACCOUNT_ID);
        assertThat(event.payload().status()).isEqualTo("INITIATED");
    }

    @Test
    void allowsPaymentOfTheFullBalance() {
        givenAccountExists();
        givenPaymentIsSaved();

        service.initiate(request("100.00", "GBP"), CORRELATION_ID);

        assertThat(account.getBalance()).isEqualByComparingTo("0.00");
    }

    @Test
    void rejectsPaymentOnePennyOverTheBalance() {
        givenAccountExists();

        assertThatThrownBy(() -> service.initiate(request("100.01", "GBP"), CORRELATION_ID))
                .isInstanceOf(InsufficientFundsException.class);

        assertNothingChanged();
    }

    @Test
    void rejectsPaymentInAnotherCurrency() {
        givenAccountExists();

        assertThatThrownBy(() -> service.initiate(request("10.00", "EUR"), CORRELATION_ID))
                .isInstanceOf(CurrencyMismatchException.class);

        assertNothingChanged();
    }

    @Test
    void rejectsUnknownAccount() {
        when(accountRepository.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.initiate(request("10.00", "GBP"), CORRELATION_ID))
                .isInstanceOf(AccountNotFoundException.class);

        verifyNoInteractions(paymentRepository, eventPublisher);
    }

    @Test
    void returnsExistingPayment() {
        Payment payment = new Payment(ACCOUNT_ID, new BigDecimal("10.00"), "GBP", "Test Merchant", CORRELATION_ID);
        when(paymentRepository.findById(payment.getPaymentId())).thenReturn(Optional.of(payment));

        assertThat(service.get(payment.getPaymentId())).isEqualTo(PaymentResponse.from(payment));
    }

    @Test
    void throwsWhenPaymentIsUnknown() {
        UUID paymentId = UUID.randomUUID();
        when(paymentRepository.findById(paymentId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(paymentId)).isInstanceOf(PaymentNotFoundException.class);
    }

    private void givenAccountExists() {
        when(accountRepository.findByIdForUpdate(ACCOUNT_ID)).thenReturn(Optional.of(account));
    }

    private void givenPaymentIsSaved() {
        when(paymentRepository.save(any(Payment.class))).thenAnswer(call -> call.getArgument(0));
    }

    private void assertNothingChanged() {
        assertThat(account.getBalance()).isEqualByComparingTo("100.00");
        verifyNoInteractions(paymentRepository, eventPublisher);
    }

    private static PaymentRequest request(String amount, String currency) {
        return new PaymentRequest(ACCOUNT_ID, new BigDecimal(amount), currency, "Test Merchant");
    }
}
