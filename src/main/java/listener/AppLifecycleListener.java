/**
 * AppLifecycleListener.java
 * アプリの起動・停止のときに呼び出されるクラス
 *
 * 起動のとき、CSSのURLに付けるバージョン（assetVersion）を決めて、アプリ全体（applicationScope）に保存する（#83）
 *   ・JSPでは style.css?v=${applicationScope.assetVersion} として読み込む（commonHead.jspf）
 *   ・ブラウザは、一度読み込んだ style.css をしばらく使い回す（キャッシュ）。URLが同じだと、
 *     デプロイでCSSが変わっても、古いCSSのまま表示されることがある。
 *     バージョンをURLに付けておくと、デプロイのたびにURLが変わるので、新しいCSSを読み込む
 *
 * 停止のとき（Tomcatの停止・アプリの再デプロイ）に、次の後片付けをする
 *   1. コネクションプールを閉じ、DBへの接続をすべて切断する
 *   2. MySQLのJDBCドライバが動かしているスレッド（使われなくなった接続の掃除役）を止める
 *   3. このアプリが登録したJDBCドライバの登録を解除する
 *   4. 最後に、ログの出力（Logback）を止める
 * 後片付けをしないと、再デプロイのたびに古いアプリの接続・スレッド・クラスがメモリに残り続ける
 * （メモリリーク）。GitHub Actions は、マージのたびに再デプロイするので、放っておくと積み重なる。
 */
package listener;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Collections;
import java.util.Properties;

import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;

import org.slf4j.ILoggerFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.LoggerContext;

import com.mysql.cj.jdbc.AbandonedConnectionCleanupThread;

import dao.ConnectionPool;

@WebListener
public class AppLifecycleListener implements ServletContextListener {

	// ログを出力する（出力先や形式は src/main/resources/logback.xml で設定する）
	private static final Logger log = LoggerFactory.getLogger(AppLifecycleListener.class);

	/**
	 * contextInitializedメソッド
	 * アプリの起動のときに呼ばれる（プールは、最初にDBを使うときに作るので、ここでは何もしない）
	 */
	@Override
	public void contextInitialized(ServletContextEvent sce) {
		String version = assetVersion(readBuildCommit(), System.currentTimeMillis());
		sce.getServletContext().setAttribute(ASSET_VERSION, version);
		log.info("アプリを起動しました（CSSのバージョン：{}）", version);
	}

	/** CSSのURLに付けるバージョンを保存する名前（JSPでは ${applicationScope.assetVersion}） */
	static final String ASSET_VERSION = "assetVersion";

	/**
	 * assetVersionメソッド
	 * CSSのURLに付けるバージョンを決める
	 * @param commit ビルドしたコミットID（GitHub Actions のビルドでは40桁。ローカルのビルドでは "local"）
	 * @param now 今の時刻（ミリ秒）
	 * @return コミットIDの先頭7桁。コミットIDが無いとき（ローカル）は、起動した時刻（起動し直すたびに変わる）
	 */
	static String assetVersion(String commit, long now) {
		if (commit != null && commit.matches("[0-9a-f]{40}")) {
			return commit.substring(0, 7);
		}
		return Long.toString(now);
	}

	/** build-info.properties から、ビルドしたコミットIDを読む（読めなければnull） */
	private String readBuildCommit() {
		try (InputStream in = getClass().getClassLoader().getResourceAsStream("build-info.properties")) {
			if (in == null) {
				return null;
			}
			Properties props = new Properties();
			props.load(in);
			return props.getProperty("build.commit");
		} catch (IOException e) {
			log.warn("ビルド情報（build-info.properties）を読み込めませんでした", e);
			return null;
		}
	}

	/**
	 * contextDestroyedメソッド
	 * アプリの停止のときに呼ばれる
	 */
	@Override
	public void contextDestroyed(ServletContextEvent sce) {
		// 1. コネクションプールを閉じる
		ConnectionPool.close();

		// 2. MySQLのJDBCドライバのスレッドを止める
		AbandonedConnectionCleanupThread.checkedShutdown();

		// 3. このアプリ（のクラスローダー）が登録したJDBCドライバだけ、登録を解除する
		ClassLoader appClassLoader = Thread.currentThread().getContextClassLoader();
		for (Driver driver : Collections.list(DriverManager.getDrivers())) {
			if (driver.getClass().getClassLoader() == appClassLoader) {
				try {
					DriverManager.deregisterDriver(driver);
				} catch (SQLException e) {
					log.warn("JDBCドライバの登録を解除できませんでした：{}", driver, e);
				}
			}
		}

		log.info("アプリを停止しました（コネクションプールを閉じました）");

		// 4. 最後に、Logbackを止める
		// Logbackには、アプリの停止のときに自分で止まる仕組みがあるが、このクラスより先に止まってしまい、
		// 上の後片付けのログが出力されなかった。そのため、web.xml でその仕組みを無効にし、ここで止める
		ILoggerFactory loggerFactory = LoggerFactory.getILoggerFactory();
		if (loggerFactory instanceof LoggerContext) {
			((LoggerContext) loggerFactory).stop();
		}
	}
}
