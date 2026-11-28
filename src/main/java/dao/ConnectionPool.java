/**
 * ConnectionPool.java
 * DBへの接続を使い回す仕組み（コネクションプール）。HikariCP を使う
 *
 * 以前は、DBを使うたびに DriverManager.getConnection() で新しく接続し、使い終わったら切断していた。
 * DBへの接続は、TCPの接続・認証・初期設定があり、処理の中でいちばん時間がかかる部分の1つ。
 * プールは、接続をいくつか開いたまま持っておき、必要なときに貸し出し、使い終わったら返してもらう。
 *   ・conn.close() は、プールの接続では「切断」ではなく「プールに返す」という意味になる
 *     （DAOの try-with-resources は、そのままでよい）
 *   ・同時に使う接続の数に上限があるので、アクセスが集中しても、DBの接続数があふれない
 *
 * 接続情報は、今までどおり設定ファイル（taskmanager.properties）から読み込む（AuthenticationInfo）。
 * プールは最初に使われたときに作り、アプリの停止・再デプロイのときに閉じる（AppLifecycleListener）。
 */
package dao;

import static contents.AuthenticationInfo.*;	// DB認証情報

import java.sql.Connection;
import java.sql.SQLException;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

public final class ConnectionPool {

	static final String POOL_NAME = "TaskManagerPool";
	static final int MAXIMUM_POOL_SIZE = 10;		// 同時に貸し出せる接続の最大数
	static final int MINIMUM_IDLE = 2;				// 使われていなくても開いておく接続の数
	static final long CONNECTION_TIMEOUT_MS = 3_000;	// 接続を借りられるまで待つ最大時間（DBが止まっているときは、3秒でエラーにする）

	// 最初に使われたときに作る（volatile：ほかのスレッドが作ったプールが、すぐに見えるようにする）
	private static volatile HikariDataSource dataSource;

	private ConnectionPool() {}

	/**
	 * getConnectionメソッド
	 * プールから接続を借りる。使い終わったら close() で返す（try-with-resources を使う）
	 * @return DBへの接続
	 * @throws SQLException 接続を借りられなかった場合（DBが止まっている、など）
	 */
	public static Connection getConnection() throws SQLException {
		return dataSource().getConnection();
	}

	/**
	 * closeメソッド
	 * プールを閉じ、開いている接続をすべて切断する（アプリの停止・再デプロイのときに呼ぶ）
	 */
	public static synchronized void close() {
		if (dataSource != null) {
			dataSource.close();
			dataSource = null;
		}
	}

	/**
	 * buildConfigメソッド
	 * プールの設定を作る（テストで設定の値を確かめられるように、作る処理だけを分けている）
	 */
	static HikariConfig buildConfig(String jdbcUrl, String user, String password) {
		HikariConfig config = new HikariConfig();
		config.setPoolName(POOL_NAME);
		config.setDriverClassName("com.mysql.cj.jdbc.Driver");	// WARの中のJDBCドライバを確実に使う
		config.setJdbcUrl(jdbcUrl);
		config.setUsername(user);
		config.setPassword(password);
		config.setMaximumPoolSize(MAXIMUM_POOL_SIZE);
		config.setMinimumIdle(MINIMUM_IDLE);
		config.setConnectionTimeout(CONNECTION_TIMEOUT_MS);
		// 起動したときにDBが止まっていても、プールを作れるようにする（DBが戻れば、自動で接続できる）
		config.setInitializationFailTimeout(-1);
		return config;
	}

	// プールを返す。まだ無ければ作る
	// 作るときだけ synchronized にして、2つのスレッドが同時に2つのプールを作らないようにする
	// （作った後は synchronized を通らないので、接続を借りるたびに待たされることはない）
	private static HikariDataSource dataSource() {
		HikariDataSource ds = dataSource;
		if (ds == null) {
			synchronized (ConnectionPool.class) {
				ds = dataSource;
				if (ds == null) {
					ds = new HikariDataSource(buildConfig(JDBC_URL, DB_USER, DB_PASS));
					dataSource = ds;
				}
			}
		}
		return ds;
	}
}
