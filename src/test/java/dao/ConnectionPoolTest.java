/**
 * ConnectionPoolTest.java
 * ConnectionPool の設定のテスト（プールは作らないので、DBが無くても実行できる）
 */
package dao;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.zaxxer.hikari.HikariConfig;

class ConnectionPoolTest {

	private final HikariConfig config = ConnectionPool.buildConfig(
			"jdbc:mysql://localhost:3306/test", "testuser", "testpass");

	@Test
	@DisplayName("接続先とユーザーは、渡された値（設定ファイルの値）を使う")
	void connectionInfo() {
		assertEquals("jdbc:mysql://localhost:3306/test", config.getJdbcUrl());
		assertEquals("testuser", config.getUsername());
		assertEquals("testpass", config.getPassword());
		assertEquals("com.mysql.cj.jdbc.Driver", config.getDriverClassName());
	}

	@Test
	@DisplayName("接続の数：最大10・待機中は最低2")
	void poolSize() {
		assertEquals(10, config.getMaximumPoolSize());
		assertEquals(2, config.getMinimumIdle());
	}

	@Test
	@DisplayName("接続を借りられないときは、3秒でエラーにする（利用者を長く待たせない）")
	void connectionTimeout() {
		assertEquals(3_000, config.getConnectionTimeout());
	}

	@Test
	@DisplayName("起動したときにDBが止まっていても、プールを作れる（DBが戻れば自動で接続する）")
	void startWithoutDatabase() {
		assertEquals(-1, config.getInitializationFailTimeout());
	}

	@Test
	@DisplayName("ログで見分けられるように、プールに名前を付ける")
	void poolName() {
		assertEquals("TaskManagerPool", config.getPoolName());
	}
}
