# SS06 HW05 - Async Audit Log & SecurityContext Propagation

## 1. Vấn đề trong code ban đầu

Code lỗi:

```java
this.writeAuditLog(toAccount, amount);

@Async
public void writeAuditLog(String toAccount, double amount) {
    String currentUser = SecurityContextHolder.getContext().getAuthentication().getName();
    Thread.sleep(2000);
}
```

Hệ thống gặp 2 lỗi:

- `@Async` không chạy bất đồng bộ vì self-invocation.
- `SecurityContextHolder` bị mất trong thread async, dẫn đến `Authentication` null.

## 2. Lỗi 1 - Self-Invocation làm bỏ qua proxy `@Async`

Spring xử lý `@Async` bằng AOP proxy. Nghĩa là lời gọi phải đi qua Spring proxy thì interceptor async mới có cơ hội chuyển method sang thread pool.

Trong code lỗi:

```java
this.writeAuditLog(toAccount, amount);
```

Đây là lời gọi nội bộ trong cùng object. Nó không đi qua Spring proxy mà gọi trực tiếp method Java bình thường. Vì vậy:

```text
@Async bị bỏ qua
Thread.sleep(2000) chạy ngay trên thread API chính
Luồng khách hàng bị block 2 giây
```

Giải pháp:

```text
BankTransactionService -> gọi AuditLogService bean khác -> đi qua Spring proxy -> @Async hoạt động
```

## 3. Lỗi 2 - Trôi SecurityContext giữa các thread

`SecurityContextHolder` mặc định lưu context bằng `ThreadLocal`.

```text
main/request thread có Authentication
async worker thread là thread khác
ThreadLocal không tự lan truyền sang thread khác
```

Nếu gọi:

```java
SecurityContextHolder.getContext().getAuthentication().getName()
```

trong async thread không có context, `getAuthentication()` có thể trả `null`, gây `NullPointerException`.

Giải pháp trong bài:

```java
return new DelegatingSecurityContextAsyncTaskExecutor(delegate);
```

`DelegatingSecurityContextAsyncTaskExecutor` capture SecurityContext tại thời điểm submit task và thiết lập lại context đó trong worker thread trước khi chạy method async.

## 4. Mã nguồn chính

```text
src/main/java/com/dangkhanhan/rikkeipay/config/AsyncSecurityConfig.java
src/main/java/com/dangkhanhan/rikkeipay/service/BankTransactionService.java
src/main/java/com/dangkhanhan/rikkeipay/service/AuditLogService.java
src/main/java/com/dangkhanhan/rikkeipay/demo/AsyncSecurityDemoRunner.java
```

## 5. Cấu hình Thread Pool bảo toàn SecurityContext

```java
@Configuration
@EnableAsync
public class AsyncSecurityConfig {

    @Bean(name = "securityContextTaskExecutor")
    public AsyncTaskExecutor securityContextTaskExecutor() {
        ThreadPoolTaskExecutor delegate = new ThreadPoolTaskExecutor();
        delegate.setCorePoolSize(2);
        delegate.setMaxPoolSize(4);
        delegate.setQueueCapacity(50);
        delegate.setThreadNamePrefix("audit-executor-");
        delegate.initialize();

        return new DelegatingSecurityContextAsyncTaskExecutor(delegate);
    }
}
```

## 6. Service đã refactor

`BankTransactionService` không tự gọi method async trong chính nó nữa:

```java
@Service
public class BankTransactionService {

    private final AuditLogService auditLogService;

    public void executeTransfer(String toAccount, double amount) {
        log.info("Core Banking: transferred {} to account {}", amount, toAccount);
        auditLogService.writeAuditLog(toAccount, amount);
        log.info("Core Banking API returned immediately after scheduling audit log");
    }
}
```

`AuditLogService` là bean riêng, method async được gọi qua Spring proxy:

```java
@Service
public class AuditLogService {

    @Async("securityContextTaskExecutor")
    public void writeAuditLog(String toAccount, double amount) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String currentUser = authentication.getName();
        Thread.sleep(2000);
    }
}
```

## 7. Build kiểm chứng

```text
> Task :clean UP-TO-DATE
> Task :compileJava
> Task :processResources
> Task :classes
> Task :resolveMainClassName
> Task :bootJar
> Task :jar
> Task :assemble
> Task :check
> Task :build

BUILD SUCCESSFUL in 4s
```

## 8. Minh chứng chạy thực tế

Log console:

```text
2026-08-19T14:18:50.333+07:00  INFO  v.t.r.demo.AsyncSecurityDemoRunner
: Demo SecurityContext prepared: user=rikkeipay-user-001, thread=main

2026-08-19T14:18:50.333+07:00  INFO  v.t.r.service.BankTransactionService
: Core Banking transfer started: toAccount=970436123456789, amount=2000000.0, thread=main

2026-08-19T14:18:50.333+07:00  INFO  v.t.r.service.BankTransactionService
: Core Banking: transferred 2000000.0 to account 970436123456789

2026-08-19T14:18:50.333+07:00  INFO  v.t.r.service.BankTransactionService
: Core Banking API returned immediately after scheduling audit log: thread=main

2026-08-19T14:18:50.334+07:00  INFO  v.t.r.demo.AsyncSecurityDemoRunner
: Main transfer method returned after 1 ms on thread=main

2026-08-19T14:18:50.334+07:00  INFO  v.t.rikkeipay.service.AuditLogService
: Audit log started: user=rikkeipay-user-001, toAccount=970436123456789, amount=2000000.0, thread=audit-executor-1

2026-08-19T14:18:52.337+07:00  INFO  v.t.rikkeipay.service.AuditLogService
: Audit log successfully written: user=rikkeipay-user-001, toAccount=970436123456789, thread=audit-executor-1
```

Kết luận từ log:

```text
Main API thread: main
Async audit thread: audit-executor-1
Main method returned after: 1 ms
Audit job still slept 2 seconds in background
Security user in async thread: rikkeipay-user-001
```

Điều này chứng minh:

- `@Async` đã chạy thật trên thread khác.
- API chính không bị block 2 giây.
- SecurityContext được truyền sang thread con an toàn.
