package vn.truongcamlinh.rikkeipay.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class BankTransactionService {

    private static final Logger log = LoggerFactory.getLogger(BankTransactionService.class);

    private final AuditLogService auditLogService;

    public BankTransactionService(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    public void executeTransfer(String toAccount, double amount) {
        log.info("Core Banking transfer started: toAccount={}, amount={}, thread={}",
                toAccount, amount, Thread.currentThread().getName());

        log.info("Core Banking: transferred {} to account {}", amount, toAccount);

        auditLogService.writeAuditLog(toAccount, amount);

        log.info("Core Banking API returned immediately after scheduling audit log: thread={}",
                Thread.currentThread().getName());
    }
}
