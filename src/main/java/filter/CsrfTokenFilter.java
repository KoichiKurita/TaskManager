/**
 * CsrfTokenFilter.java
 * CSRF（クロスサイト・リクエスト・フォージェリ）対策のフィルター
 *
 * CSRFとは
 *   ログイン中の利用者に、攻撃者が用意した罠のページを開かせ、そこから本人の意図しない
 *   リクエスト（タスクの削除、パスワードの変更など）を、このアプリへ送らせる攻撃。
 *   ブラウザはCookie（セッションID）を自動で付けるため、アプリからは本人の操作に見えてしまう。
 *
 * 対策（Synchronizer Token パターン）
 *   1. セッションごとに、推測できない乱数のトークンを発行し、セッションに保存する
 *   2. 画面のフォームに、そのトークンを hidden 項目（csrfToken）として埋め込む
 *   3. POSTリクエストを受けたら、送られてきたトークンとセッションのトークンが一致するか確認する
 *      一致しなければ 403（Forbidden）を返す
 *   罠のページからは、利用者のセッションのトークンを読み取れないので、正しいリクエストを作れない。
 *   データを変更する操作は、すべてPOSTで受け付ける（GETでは変更しない）ことが前提になる。
 */
package filter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import model.ClientIp;

@WebFilter("/*")
public class CsrfTokenFilter extends HttpFilter {
	private static final long serialVersionUID = 1L;

	// ログを出力する（出力先や形式は src/main/resources/logback.xml で設定する）
	private static final Logger log = LoggerFactory.getLogger(CsrfTokenFilter.class);

	// セッションとフォームで使うトークンの名前（JSPでは ${sessionScope.csrfToken} で参照する）
	public static final String TOKEN_NAME = "csrfToken";

	// 暗号論的に安全な乱数生成器（java.util.Random は予測できるので使わない）
	private static final SecureRandom RANDOM = new SecureRandom();

	/**
	 * doFilterメソッド
	 * セッションにトークンが無ければ発行し、POSTリクエストの場合はトークンを検証する
	 */
	@Override
	protected void doFilter(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws IOException, ServletException {

		// CSS・ヘルスチェックは対象外（セッションを作らないようにする）
		String path = request.getServletPath();
		if (path.startsWith("/css/") || path.equals("/health")) {
			chain.doFilter(request, response);
			return;
		}

		// パラメータを読む前に文字コードを設定する
		// （フィルターの実行順は保証されないため、SetEncodingFilter より先に動いても日本語が文字化けしないようにする）
		if (request.getCharacterEncoding() == null) {
			request.setCharacterEncoding("UTF-8");
		}

		// セッションにトークンが無ければ発行する
		HttpSession session = request.getSession();
		String sessionToken = (String)session.getAttribute(TOKEN_NAME);
		if (sessionToken == null) {
			sessionToken = regenerateToken(session);
		}

		// POSTリクエストの場合は、送られてきたトークンを検証する
		if ("POST".equalsIgnoreCase(request.getMethod())) {
			String requestToken = request.getParameter(TOKEN_NAME);
			if (!isSameToken(sessionToken, requestToken)) {
				log.warn("CSRFトークンが一致しないPOSTリクエストを拒否しました：path={} ip={}", path, ClientIp.of(request));
				response.sendError(HttpServletResponse.SC_FORBIDDEN);
				return;
			}
		}

		chain.doFilter(request, response);
	}

	/**
	 * regenerateTokenメソッド
	 * 新しいトークンを発行してセッションに保存する（ログイン成功時にも呼び出す）
	 * @param session セッション
	 * @return 発行したトークン
	 */
	public static String regenerateToken(HttpSession session) {
		byte[] bytes = new byte[32];	// 256ビットの乱数
		RANDOM.nextBytes(bytes);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		session.setAttribute(TOKEN_NAME, token);
		return token;
	}

	/**
	 * isSameTokenメソッド
	 * 2つのトークンが一致するかを、処理時間から内容を推測されない方法で比較する
	 * （String.equals は先頭から1文字ずつ比べて、違った時点で終わるため、時間の差から推測される恐れがある）
	 */
	private boolean isSameToken(String expected, String actual) {
		if (expected == null || actual == null) {
			return false;
		}
		return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
	}
}
