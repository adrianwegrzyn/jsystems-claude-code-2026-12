package pl.course.copilot.cases.persistence;

import java.util.function.Supplier;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Runs work in one transaction on the writer data source (the primary one). */
@Component
public class WriterTransactions {

	private final TransactionTemplate template;

	public WriterTransactions(DataSource writerDataSource) {
		this.template = new TransactionTemplate(new DataSourceTransactionManager(writerDataSource));
	}

	public <T> T call(Supplier<T> work) {
		return template.execute(status -> work.get());
	}

	public void run(Runnable work) {
		template.executeWithoutResult(status -> work.run());
	}
}
