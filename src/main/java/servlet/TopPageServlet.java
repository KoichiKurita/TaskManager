/**
 * TopPageServlet.java
 * Getリクエストを受けると、訪問者番号を取得し、トップページの画面を表示するコントローラクラス
 *
 * 訪問者のカウント方法
 *   ・初回アクセス時に訪問者ID（UUID）を発行し、Cookieに保存する
 *   ・2回目以降はCookieの訪問者IDで同一人物と判定し、初回と同じ番号を表示する
 *   ・番号はDB（visitorsテーブル）に保存するので、Tomcatを再起動しても消えない
 *   ・検索エンジンのクローラー等（Cookieを保存しないため、毎回別人になる）はカウントしない
 *
 * 制限事項
 *   ・Cookieを削除した場合や、別のブラウザ・端末からのアクセスは別人としてカウントされる
 */
package servlet;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

import javax.servlet.RequestDispatcher;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import model.GetVisitorNoLogic;

@WebServlet("/TopPageServlet")
public class TopPageServlet extends HttpServlet {
	private static final long serialVersionUID = 1L;

	// 訪問者IDを保存するCookieの名前
	private static final String VISITOR_COOKIE_NAME = "visitor_id";

	// Cookieの有効期限（秒）：400日（Chromeなどで設定できる上限）
	private static final int VISITOR_COOKIE_MAX_AGE = 60 * 60 * 24 * 400;

	// クローラー・監視ツール等とみなすUser-Agentのパターン（大文字小文字を区別しない）
	private static final Pattern BOT_USER_AGENT =
			Pattern.compile("bot|crawl|spider|slurp|curl|wget|python-requests|monitor", Pattern.CASE_INSENSITIVE);

	/**
	 * doGetメソッド
	 * 訪問者番号を取得し、トップページの画面（topPage.jsp）へフォワードする
	 * @see HttpServlet#doGet(HttpServletRequest request, HttpServletResponse response)
	 */
	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		// クローラー等の場合はカウントせず、そのままトップページを表示する
		if (!isBot(request)) {

			// Cookieから訪問者IDを取得する（無い・不正な値の場合は新しく発行する）
			String visitorId = getVisitorIdFromCookie(request);
			if (visitorId == null) {
				visitorId = UUID.randomUUID().toString();
			}

			// Cookieを（再）発行し、有効期限を延長する
			addVisitorCookie(request, response, visitorId);

			// 訪問者番号を取得する（DBエラーの場合はnull → 画面では番号を表示しない）
			GetVisitorNoLogic bo = new GetVisitorNoLogic();
			Integer visitorNo = bo.execute(visitorId);

			// 訪問者番号はこのリクエスト専用の値なので、リクエストスコープに保存する
			request.setAttribute("visitorNo", visitorNo);
		}

		// topPage.jspへフォワードする
		RequestDispatcher dispatcher = request.getRequestDispatcher("WEB-INF/jsp/topPage.jsp");
		dispatcher.forward(request, response);
	}

	/**
	 * isBotメソッド
	 * User-Agentからクローラー・監視ツール等かどうかを判定する
	 * @param request リクエスト
	 * @return クローラー等であればtrue（User-Agentが無い場合もtrue）
	 */
	private boolean isBot(HttpServletRequest request) {
		String userAgent = request.getHeader("User-Agent");
		if (userAgent == null || userAgent.isBlank()) {
			return true;
		}
		return BOT_USER_AGENT.matcher(userAgent).find();
	}

	/**
	 * getVisitorIdFromCookieメソッド
	 * Cookieから訪問者IDを取得する
	 * @param request リクエスト
	 * @return 訪問者ID（Cookieが無い、またはUUIDの形式でない場合はnull）
	 */
	private String getVisitorIdFromCookie(HttpServletRequest request) {
		Cookie[] cookies = request.getCookies();
		if (cookies == null) {
			return null;
		}

		for (Cookie cookie : cookies) {
			if (VISITOR_COOKIE_NAME.equals(cookie.getName())) {
				// 改ざんされた値をDBに入れないよう、UUIDの形式かチェックする
				try {
					return UUID.fromString(cookie.getValue()).toString();
				} catch (IllegalArgumentException e) {
					return null;
				}
			}
		}
		return null;
	}

	/**
	 * addVisitorCookieメソッド
	 * 訪問者IDをCookieに保存する
	 * Servlet 4.0のCookieクラスはSameSite属性を設定できないため、Set-Cookieヘッダーを直接書く
	 * @param request リクエスト
	 * @param response レスポンス
	 * @param visitorId 訪問者ID
	 */
	private void addVisitorCookie(HttpServletRequest request, HttpServletResponse response, String visitorId) {
		// Path：このアプリ（/TaskManager）の中だけでCookieを送る
		String path = request.getContextPath().isEmpty() ? "/" : request.getContextPath();

		StringBuilder header = new StringBuilder();
		header.append(VISITOR_COOKIE_NAME).append("=").append(visitorId);
		header.append("; Max-Age=").append(VISITOR_COOKIE_MAX_AGE);
		header.append("; Path=").append(path);
		header.append("; HttpOnly");		// JavaScriptから読めないようにする（XSS対策）
		header.append("; SameSite=Lax");	// 他サイトからのリクエストには基本的に送らない（CSRF対策）
		if (request.isSecure()) {
			header.append("; Secure");		// HTTPSの場合のみ送信する
		}

		response.addHeader("Set-Cookie", header.toString());
	}
}
