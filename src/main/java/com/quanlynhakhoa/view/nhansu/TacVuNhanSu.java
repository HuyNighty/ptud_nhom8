package com.quanlynhakhoa.view.nhansu;

import com.quanlynhakhoa.security.AccessDeniedException;
import java.sql.SQLException;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.SwingWorker;

final class TacVuNhanSu {
    static <T> void run(Callable<T> task, Consumer<T> success, Consumer<String> failure) {
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return task.call(); }

            @Override protected void done() {
                try {
                    success.accept(get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    failure.accept("Thao tác bị gián đoạn. Hãy tải lại.");
                } catch (ExecutionException e) {
                    failure.accept(message(e.getCause()));
                }
            }
        }.execute();
    }

    private static String message(Throwable problem) {
        if (problem instanceof AccessDeniedException) return "Bạn không có quyền hoặc phiên đăng nhập đã kết thúc.";
        if (problem instanceof IllegalArgumentException) return problem.getMessage();
        if (problem instanceof SQLException sql && sql.getErrorCode() == 229) return "Tài khoản SQL chưa có quyền cho chức năng này.";
        return "Không xác nhận được thao tác. Kiểm tra kết nối và cấu trúc SQL, sau đó tải lại.";
    }

    private TacVuNhanSu() {}
}
