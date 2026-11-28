/**
 * ErrorPageServlet.java
 * 共通のエラーページを表示するコントローラクラス
 *
 * web.xml の error-page の設定により、次の場合にTomcatから呼び出される
 *   ・Servletが response.sendError(400・403・404・405) を呼び出したとき
 *   ・存在しないURLにアクセスされたとき（404）
 *   ・処理中に例外が投げられ、どこでも catch されなかったとき（500）
 *
 * 利用者には、何が起きたかと、次に何をすればよいかだけを表示する。
 * 例外の内容（スタックトレース）やTomcatのバージョンは画面に出さず、ログにだけ記録する
 * （攻撃者に、内部の作りやバージョンの手がかりを与えないため）。
 */
package servlet;

import java.io.IOException;

import javax.servlet.RequestDispatcher;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@WebServlet("/error")
public class ErrorPageServlet extends HttpServlet {
	private static final long serialVersionUID = 1L;

	// ログを出力する（出力先や形式は src/main/resources/logback.xml で設定する）
	private static final Logger log = LoggerFactory.getLogger(ErrorPageServlet.class);

	/**
	 * serviceメソッド
	 * GET・POSTなど、どのメソッドのリクエストで起きたエラーでも、同じように表示する
	 * （doGet だけにすると、POSTで起きたエラー（CSRFの403など）を表示できないため）
	 */
	@Override
	protected void service(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		// Tomcatが、エラーの情報をリクエストの属性に入れて渡してくれる
		Integer statusCode = (Integer) request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
		Throwable exception = (Throwable) request.getAttribute(RequestDispatcher.ERROR_EXCEPTION);
		String uri = (String) request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);

		// /error を直接開かれた場合は、「ページが見つかりません」として扱う
		int status = (statusCode != null) ? statusCode : HttpServletResponse.SC_NOT_FOUND;

		if (exception != null) {
			// 予期しない例外：原因を調べられるよう、例外の内容をログに残す（画面には出さない）
			log.error("処理中に例外が発生しました：{} {}", request.getMethod(), uri, exception);
		} else if (status >= 500) {
			log.error("サーバーのエラーを返しました：status={} {} {}", status, request.getMethod(), uri);
		}

		String[] message = messageFor(status);
		request.setAttribute("errorStatus", status);
		request.setAttribute("errorTitle", message[0]);
		request.setAttribute("errorMessage", message[1]);

		// ステータスコードは、エラーの内容のまま返す（404なら404。200にしない）
		response.setStatus(status);
		RequestDispatcher dispatcher = request.getRequestDispatcher("/WEB-INF/jsp/error.jsp");
		dispatcher.forward(request, response);
	}

	/**
	 * messageForメソッド
	 * ステータスコードに合わせて、画面に表示する見出しと説明を返す
	 * @param status HTTPステータスコード
	 * @return [0] 見出し、[1] 説明
	 */
	static String[] messageFor(int status) {
		switch (status) {
		case HttpServletResponse.SC_BAD_REQUEST:			// 400
			return new String[] { "リクエストが正しくありません",
					"URLやボタンの操作に誤りがありました。トップページから、もう一度操作してください。" };
		case HttpServletResponse.SC_FORBIDDEN:				// 403
			return new String[] { "この操作は受け付けられませんでした",
					"画面を開いてから時間がたった可能性があります。画面を開き直してから、もう一度操作してください。" };
		case HttpServletResponse.SC_NOT_FOUND:				// 404
			return new String[] { "ページが見つかりません",
					"URLが間違っているか、ページが削除された可能性があります。" };
		case HttpServletResponse.SC_METHOD_NOT_ALLOWED:		// 405
			return new String[] { "この方法では操作できません",
					"画面のボタンから操作してください。" };
		default:
			if (status >= 500) {
				return new String[] { "エラーが発生しました",
						"一時的な問題の可能性があります。時間をおいてから、もう一度お試しください。" };
			}
			return new String[] { "リクエストを処理できませんでした",
					"トップページから、もう一度操作してください。" };
		}
	}
}
