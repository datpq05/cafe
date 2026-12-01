package com.artisan.cafe.common.db;

import com.artisan.cafe.common.security.CurrentUser;
import jakarta.persistence.EntityManagerFactory;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionDefinition;

/**
 * Khai báo người thao tác cho PostgreSQL ngay khi mở transaction. Giá trị chỉ sống trong transaction
 * nên kết nối trả về pool không giữ lại người dùng trước.
 */
public class SessionContextTransactionManager extends JpaTransactionManager {

    public SessionContextTransactionManager(EntityManagerFactory emf) {
        super(emf);
    }

    @Override
    protected void doBegin(Object transaction, TransactionDefinition definition) {
        super.doBegin(transaction, definition);
        boolean declared = false;
        try (PreparedStatement st = DataSourceUtils.getConnection(getDataSource()).prepareStatement(
                """
                SELECT set_config('app.employee_id', ?, true),
                       set_config('app.customer_id', ?, true),
                       set_config('app.ip', ?, true)
                """)) {
            st.setString(1, CurrentUser.employeeId().map(String::valueOf).orElse(""));
            st.setString(2, CurrentUser.customerId().map(String::valueOf).orElse(""));
            st.setString(3, RequestIp.current());
            st.execute();
            declared = true;
        } catch (SQLException e) {
            throw new CannotCreateTransactionException("Không khai báo được người thao tác", e);
        } finally {
            if (!declared) { // gồm cả Error: không để transaction dở bám vào luồng
                doCleanupAfterCompletion(transaction);
            }
        }
    }
}
