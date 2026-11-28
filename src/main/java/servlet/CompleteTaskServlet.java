/**
 * CompleteTaskServlet.java
 * タスクの完了／未完了を切り替えるコントローラクラス（#18）
 *
 * タスク一覧（taskMenu.jsp）の「完了にする」「未完了に戻す」ボタンから、POSTで呼び出される
 *   taskId    ：切り替えるタスクのID
 *   completed ：true（完了にする）・false（未完了に戻す）
 * 切り替えたら、タスク一覧にリダイレクトする（再読み込みで、同じPOSTが送り直されないように）
 *
 * 安全のために
 *   ・データを変更する操作なので、POSTでだけ受け付ける（CSRFトークンは CsrfTokenFilter が確認する）
 *   ・他のユーザーのタスクは変更できない（SQLの条件に user_id を入れる。見つからなければ404）
 *   ・ログインが必要なページなので、LoginCheckFilter が、ログインしていない人をトップページへ戻す
 */
package servlet;

import java.io.IOException;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import dao.TasksDAO;
import model.User;

@WebServlet("/CompleteTaskServlet")
public class CompleteTaskServlet extends HttpServlet {
	private static final long serialVersionUID = 1L;

	/**
	 * doGetメソッド
	 * この操作はPOSTでのみ受け付ける（GETでデータを変更しない。CSRF対策）
	 */
	@Override
	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
	}

	/**
	 * doPostメソッド
	 * タスクの完了／未完了を切り替えて、タスク一覧に戻る
	 */
	@Override
	protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		// タスクIDを数値に変換する（数値でなければ400）
		int taskId;
		try {
			taskId = Integer.parseInt(request.getParameter("taskId"));
		} catch (NumberFormatException e) {
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}

		// completed は "true" か "false" だけを受け付ける（それ以外は400）
		Boolean completed = parseCompleted(request.getParameter("completed"));
		if (completed == null) {
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}

		// ログインユーザーのタスクだけを切り替える（ユーザIDは、リクエストではなくセッションから取得する）
		User loginUser = (User) request.getSession().getAttribute("user");
		if (!new TasksDAO().setCompleted(taskId, loginUser.getUserId(), completed)) {
			// タスクが無い、または他のユーザーのタスク
			response.sendError(HttpServletResponse.SC_NOT_FOUND);
			return;
		}

		// タスク一覧へリダイレクトする（PRG：Post / Redirect / Get）
		response.sendRedirect("TaskMenuServlet");
	}

	/**
	 * parseCompletedメソッド
	 * @param value リクエストパラメータの値
	 * @return "true" なら true、"false" なら false、それ以外は null
	 */
	static Boolean parseCompleted(String value) {
		if ("true".equals(value)) {
			return Boolean.TRUE;
		}
		if ("false".equals(value)) {
			return Boolean.FALSE;
		}
		return null;
	}
}
