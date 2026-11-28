/**
 * HealthCheckServlet.java
 * アプリの稼働状態を返すヘルスチェック用のコントローラクラス
 *
 * 用途
 *   ・自動デプロイ後に「新しいWARが起動し、DBにも接続できるか」を確認する
 *   ・将来、死活監視（外形監視）を入れる場合の監視先URLにする
 *
 * レスポンス（text/plain）
 *   正常 : HTTP 200  「status=OK db=UP version=1.1.0-SNAPSHOT commit=xxxx」
 *   異常 : HTTP 503  「status=NG db=DOWN ...」
 *
 * ※トップページ（TopPageServlet）を監視に使うと訪問者数が増えてしまうため、専用のURLを用意する
 */
package servlet;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.util.Properties;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dao.HealthCheckDAO;

@WebServlet("/health")
public class HealthCheckServlet extends HttpServlet {
	private static final long serialVersionUID = 1L;

	// ログを出力する（出力先や形式は src/main/resources/logback.xml で設定する）
	private static final Logger log = LoggerFactory.getLogger(HealthCheckServlet.class);

	// ビルド情報（起動時に1回だけ読み込む）
	private String buildVersion = "unknown";
	private String buildCommit = "unknown";

	/**
	 * initメソッド
	 * クラスパス上の build-info.properties からビルド情報を読み込む
	 */
	@Override
	public void init() throws ServletException {
		try (InputStream in = getClass().getClassLoader().getResourceAsStream("build-info.properties")) {
			if (in != null) {
				Properties props = new Properties();
				props.load(in);
				buildVersion = props.getProperty("build.version", "unknown");
				buildCommit = props.getProperty("build.commit", "unknown");
			}
		} catch (IOException e) {
			// ビルド情報が読めなくてもヘルスチェック自体は動かす
			log.warn("ビルド情報（build-info.properties）を読み込めませんでした", e);
		}
	}

	/**
	 * doGetメソッド
	 * DB接続を確認し、稼働状態をテキストで返す
	 */
	@Override
	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		boolean dbUp = new HealthCheckDAO().isDatabaseUp();

		// 監視結果がキャッシュされないようにする
		response.setHeader("Cache-Control", "no-store");
		response.setContentType("text/plain; charset=UTF-8");
		response.setStatus(dbUp ? HttpServletResponse.SC_OK : HttpServletResponse.SC_SERVICE_UNAVAILABLE);

		PrintWriter out = response.getWriter();
		out.println("status=" + (dbUp ? "OK" : "NG")
				+ " db=" + (dbUp ? "UP" : "DOWN")
				+ " version=" + buildVersion
				+ " commit=" + buildCommit);
	}
}
