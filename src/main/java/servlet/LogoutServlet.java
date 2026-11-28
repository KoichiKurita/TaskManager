/**
 * LogoutServlet.java
 * ログアウトを処理するコントローラクラス
 * Getリクエストを受けると、ログアウトの確認画面を表示する
 * 確認画面の「はい」ボタン（action=logout）のPostリクエストでは、ログアウトする
 *
 * ログアウトもPOSTでのみ受け付ける（罠のページから勝手にログアウトさせられるのを防ぐ。CSRF対策）
 */
package servlet;

import java.io.IOException;

import javax.servlet.RequestDispatcher;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

@WebServlet("/LogoutServlet")
public class LogoutServlet extends HttpServlet {
	private static final long serialVersionUID = 1L;

	/**
	 * doGetメソッド
	 * ログアウトの確認画面にフォワードする
	 * @see HttpServlet#doGet(HttpServletRequest request, HttpServletResponse response)
	 */
	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		// 動作を決定するリクエストパラメータの取得
		String action = request.getParameter("action");

		if ("confirm".equals(action)) {
			// ログアウト確認画面をリクエストしたとき
			RequestDispatcher dispatcher = request.getRequestDispatcher("WEB-INF/jsp/logoutConfirm.jsp");
			dispatcher.forward(request, response);

		} else if ("logout".equals(action)) {
			// ログアウトはPOSTでのみ受け付ける
			response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);

		} else {
			// actionが無い、または想定外の値の場合
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
		}
	}

	/**
	 * doPostメソッド
	 * 確認画面の「はい」ボタン（action=logout）の場合、ログアウトする
	 * @see HttpServlet#doPost(HttpServletRequest request, HttpServletResponse response)
	 */
	protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		if (!"logout".equals(request.getParameter("action"))) {
			// actionが無い、または想定外の値の場合
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}

		// ログアウトを実行する（セッションごと破棄し、ユーザ情報・タスク情報・CSRFトークンを削除する）
		HttpSession session = request.getSession();
		session.invalidate();

		// ログアウト完了画面(logoutOK.jsp)へフォワードする
		RequestDispatcher dispatcher = request.getRequestDispatcher("WEB-INF/jsp/logoutOK.jsp");
		dispatcher.forward(request, response);
	}
}
