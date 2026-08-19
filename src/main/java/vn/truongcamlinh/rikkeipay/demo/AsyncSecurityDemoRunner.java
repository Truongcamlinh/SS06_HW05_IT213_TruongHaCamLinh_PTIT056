package vn.truongcamlinh.rikkeipay.demo;

import vn.truongcamlinh.rikkeipay.service.BankTransactionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class AsyncSecurityDemoRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AsyncSecurityDemoRunner.class);

    private final BankTransactionService bankTransactionService;

    public AsyncSecurityDemoRunner(BankTransactionService bankTransactionService) {
        this.bankTransactionService = bankTransactionService;
    }

    @Override
    public void run(String... args) throws Exception {
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                "rikkeipay-user-001",
                "N/A",
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
        );
        SecurityContextHolder.getContext().setAuthentication(authentication);

        log.info("Demo SecurityContext prepared: user={}, thread={}",
                authentication.getName(), Thread.currentThread().getName());

        long startedAt = System.currentTimeMillis();
        bankTransactionService.executeTransfer("970436123456789", 2_000_000);
        long elapsedMs = System.currentTimeMillis() - startedAt;

        log.info("Main transfer method returned after {} ms on thread={}",
                elapsedMs, Thread.currentThread().getName());

        Thread.sleep(2500);
        SecurityContextHolder.clearContext();
    }
}
