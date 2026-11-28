package com.bankingsystem.transaction.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.transaction.entity.Beneficiary;
import com.bankingsystem.transaction.entity.BillPayment;
import com.bankingsystem.transaction.entity.StandingOrder;
import com.bankingsystem.transaction.helper.ApiResponse;
import com.bankingsystem.transaction.service.PaymentExtrasService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PaymentExtrasController {

    private final PaymentExtrasService paymentExtrasService;

    @PostMapping("/beneficiaries")
    public ResponseEntity<ApiResponse<Beneficiary>> addBeneficiary(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.<Beneficiary>builder()
                .success(true)
                .message("Beneficiary added")
                .data(paymentExtrasService.addBeneficiary(body.get("accountNumber"), body.get("nickname")))
                .build());
    }

    @GetMapping("/beneficiaries")
    public ResponseEntity<ApiResponse<List<Beneficiary>>> listBeneficiaries() {
        return ResponseEntity.ok(ApiResponse.<List<Beneficiary>>builder()
                .success(true)
                .message("Beneficiaries fetched")
                .data(paymentExtrasService.listBeneficiaries())
                .build());
    }

    @DeleteMapping("/beneficiaries/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteBeneficiary(@PathVariable Long id) {
        paymentExtrasService.deleteBeneficiary(id);
        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .success(true)
                .message("Beneficiary removed")
                .build());
    }

    @PostMapping("/standing-orders")
    public ResponseEntity<ApiResponse<StandingOrder>> createStandingOrder(@RequestBody Map<String, Object> body) {
        StandingOrder order = paymentExtrasService.createStandingOrder(
                Long.valueOf(String.valueOf(body.get("fromAccountId"))),
                Long.valueOf(String.valueOf(body.get("toAccountId"))),
                new BigDecimal(String.valueOf(body.get("amount"))),
                (String) body.get("description"),
                StandingOrder.Frequency.valueOf(String.valueOf(body.get("frequency"))),
                LocalDate.parse(String.valueOf(body.get("firstExecutionDate"))));
        return ResponseEntity.ok(ApiResponse.<StandingOrder>builder()
                .success(true)
                .message("Standing order created")
                .data(order)
                .build());
    }

    @GetMapping("/standing-orders")
    public ResponseEntity<ApiResponse<List<StandingOrder>>> listStandingOrders() {
        return ResponseEntity.ok(ApiResponse.<List<StandingOrder>>builder()
                .success(true)
                .message("Standing orders fetched")
                .data(paymentExtrasService.listStandingOrders())
                .build());
    }

    @DeleteMapping("/standing-orders/{id}")
    public ResponseEntity<ApiResponse<Void>> cancelStandingOrder(@PathVariable Long id) {
        paymentExtrasService.cancelStandingOrder(id);
        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .success(true)
                .message("Standing order cancelled")
                .build());
    }

    @GetMapping("/billers")
    public ResponseEntity<ApiResponse<List<Map<String, String>>>> listBillers() {
        return ResponseEntity.ok(ApiResponse.<List<Map<String, String>>>builder()
                .success(true)
                .message("Billers fetched")
                .data(paymentExtrasService.listBillers())
                .build());
    }

    @PostMapping("/bill-payments")
    public ResponseEntity<ApiResponse<BillPayment>> payBill(
            @RequestBody Map<String, Object> body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        BillPayment payment = paymentExtrasService.payBill(
                Long.valueOf(String.valueOf(body.get("accountId"))),
                (String) body.get("billerCode"),
                (String) body.get("billReference"),
                new BigDecimal(String.valueOf(body.get("amount"))),
                idempotencyKey);
        return ResponseEntity.ok(ApiResponse.<BillPayment>builder()
                .success(true)
                .message("Bill paid successfully")
                .data(payment)
                .build());
    }

    @GetMapping("/bill-payments")
    public ResponseEntity<ApiResponse<List<BillPayment>>> listBillPayments() {
        return ResponseEntity.ok(ApiResponse.<List<BillPayment>>builder()
                .success(true)
                .message("Bill payments fetched")
                .data(paymentExtrasService.listBillPayments())
                .build());
    }
}
