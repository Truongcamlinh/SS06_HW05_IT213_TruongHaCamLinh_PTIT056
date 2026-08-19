package vn.truongcamlinh.rikkeipay.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

    @Async("securityContextTaskExecutor")
    public void writeAuditLog(String toAccount, double amount) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null) {
            log.error("Audit log failed: SecurityContext Authentication is null on thread={}",
                    Thread.currentThread().getName());
            return;
        }

        String currentUser = authentication.getName();
        log.info("Audit log started: user={}, toAccount={}, amount={}, thread={}",
                currentUser, toAccount, amount, Thread.currentThread().getName());

        try {
            Thread.sleep(2000);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.error("Audit log interrupted for transaction to {}", toAccount, exception);
            return;
        }

        log.info("Audit log successfully written: user={}, toAccount={}, thread={}",
                currentUser, toAccount, Thread.currentThread().getName());
    }
}
