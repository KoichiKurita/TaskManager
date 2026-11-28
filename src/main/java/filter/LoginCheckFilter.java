/**
 * LoginCheckFilter.java
 * ログインしているか確認し、していない場合は、トップページ(TopPageServlet)にリダイレクトする
 *
 * 方式：すべてのリクエストを対象にし、「ログインしなくても開けるページ」だけを除外する
 *   以前は「ログインが必要なページ」を列挙していたため、ページを追加したときに列挙し忘れると、
 *   ログインしなくても開けてしまっていた（実際に LogoutServlet が漏れていた）。
 *   除外する方式なら、列挙し忘れても「ログインが必要」になるだけなので、安全な側に倒れる。
 *
 * 対象外（このフィルターでは確認しない）
 *   ・PUBLIC_PATHS に書いたServlet（トップページ・ログイン・新規登録・ヘルスチェック・エラーページ）
 *   ・Servletに対応しないURL（CSSなどの静的ファイル、存在しないURL）。存在しないURLは404のエラーページになる
 */
package filter;

import java.io.IOException;
import java.util.Set;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebFilter("/*")
public class LoginCheckFilter extends HttpFilter {
	private static final long serialVersionUID = 1L;

	// ログインしなくても開けるServletのパス（ここに無いServletは、すべてログインが必要）
	static final Set<String> PUBLIC_PATHS = Set.of(
			"/TopPageServlet",		// トップページ
			"/LoginServlet",		// ログイン
			"/RegisterUserServlet",	// 新規ユーザー登録
			"/health",				// ヘルスチェック（デプロイの確認・監視で使う）
			"/error");				// エラーページ（直接開かれた場合）

	// Tomcatが用意しているServletの名前（静的ファイル・存在しないURLを処理する default と、JSPを処理する jsp）
	private static final Set<String> CONTAINER_SERVLETS = Set.of("default", "jsp");

	/**
	 * doFilterメソッド
	 * ログインが必要なページで、ログインしていなければ、トップページへリダイレクトする
	 */
	@Override
	protected void doFilter(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws IOException, ServletException {

		// このリクエストを処理するServletの名前（Servlet 4.0 の機能）
		String servletName = request.getHttpServletMapping().getServletName();

		if (requiresLogin(servletName, request.getServletPath()) && !isLoggedIn(request)) {
			// ログインしていない場合、TopPageServletにリダイレクトする
			response.sendRedirect(request.getContextPath() + "/TopPageServlet");
			return;
		}

		// ログインしている場合、またはログインが不要なページの場合、通常の遷移を行う
		chain.doFilter(request, response);
	}

	/**
	 * requiresLoginメソッド
	 * ログインが必要なリクエストかどうか
	 * @param servletName このリクエストを処理するServletの名前
	 * @param servletPath Servletのパス（例：/TaskMenuServlet）
	 * @return ログインが必要ならtrue
	 */
	static boolean requiresLogin(String servletName, String servletPath) {
		if (servletName == null || CONTAINER_SERVLETS.contains(servletName)) {
			return false;	// 静的ファイル・存在しないURL（404）
		}
		return !PUBLIC_PATHS.contains(servletPath);
	}

	// セッションにログイン中のユーザー情報があるか（セッションが無ければ、新しく作らない）
	private static boolean isLoggedIn(HttpServletRequest request) {
		HttpSession session = request.getSession(false);
		return session != null && session.getAttribute("user") != null;
	}
}
