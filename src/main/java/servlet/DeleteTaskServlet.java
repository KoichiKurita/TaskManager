/**
 * DeleteTaskServlet.java
 * タスクの削除を処理するコントロールクラス
 * Getリクエストを受けると、削除の確認画面を表示する
 * 確認画面の「削除」ボタン（action=delete）のPostリクエストでは、タスクを削除する
 *
 * データを変更する操作（削除）は、POSTでのみ受け付ける（CSRF対策）
 *
 * 認可（アクセス制御）について
 *   ・ログインユーザーのユーザIDは、必ずセッションから取得する（リクエストの値は信用しない）
 *   ・タスクの取得・削除は、ログインユーザーが所有するタスクに限定する（DAOのSQLで user_id を条件にする）
 *   ・他のユーザーのタスクIDを指定された場合は、404（見つからない）を返す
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

import model.DeleteTaskLogic;
import model.GetTaskLogic;
import model.Task;
import model.User;

@WebServlet("/DeleteTaskServlet")
public class DeleteTaskServlet extends HttpServlet {
	private static final long serialVersionUID = 1L;

	/**
	 * doGetメソッド
	 * 削除の確認画面にフォワードする
	 * @see HttpServlet#doGet(HttpServletRequest request, HttpServletResponse response)
	 */
	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		// フォワード先
		String forwardPath = null;

		// 動作を決定するリクエストパラメータを取得
		String action = request.getParameter("action");

		// セッションスコープからログインユーザーを取得
		HttpSession session = request.getSession();
		User loginUser = (User)session.getAttribute("user");

		if ("confirm".equals(action)) {
			// タスク削除の確認をリクエストしたとき

			// 削除対象のタスクのタスクIDをリクエストパラメータから取得する
			Integer taskId = parseTaskId(request.getParameter("taskId"));
			if (taskId == null) {
				// タスクIDが無い、または数字でない場合
				response.sendError(HttpServletResponse.SC_BAD_REQUEST);
				return;
			}

			// 削除対象のタスクを、ログインユーザーの所有に限定して取得する
			GetTaskLogic getTskLgcBo = new GetTaskLogic();
			Task task = getTskLgcBo.execute(taskId, loginUser.getUserId());

			if (task == null) {
				// 存在しない、または他のユーザーのタスクの場合
				response.sendError(HttpServletResponse.SC_NOT_FOUND);
				return;
			}

			// タスクをセッションスコープに保存
			session.setAttribute("task", task);

			// タスク削除確認画面(deleteTaskConfirm.jsp)をフォワード先に指定
			forwardPath = "WEB-INF/jsp/deleteTaskConfirm.jsp";

		} else if ("delete".equals(action)) {
			// 削除はPOSTでのみ受け付ける（GETでデータを変更しない）
			response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
			return;

		} else {
			// actionが無い、または想定外の値の場合
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}

		// 遷移先へフォワード
		RequestDispatcher dispatcher = request.getRequestDispatcher(forwardPath);
		dispatcher.forward(request, response);
	}

	/**
	 * doPostメソッド
	 * 確認画面の「削除」ボタン（action=delete）の場合、確認したタスク（セッションに保存したもの）を削除する
	 * @see HttpServlet#doPost(HttpServletRequest request, HttpServletResponse response)
	 */
	protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		if (!"delete".equals(request.getParameter("action"))) {
			// actionが無い、または想定外の値の場合
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}

		HttpSession session = request.getSession();
		User loginUser = (User)session.getAttribute("user");
		Task deleteTask = (Task)session.getAttribute("task");

		if (deleteTask == null) {
			// 確認画面を経由していない、または削除済み（画面の再読み込みによる二重送信など）
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}

		// タスクを削除する（ログインユーザーが所有するタスクのみ削除される）
		DeleteTaskLogic bo = new DeleteTaskLogic();
		boolean result = bo.execute(deleteTask.getTaskId(), loginUser.getUserId());

		String forwardPath;
		if (result) {
			// タスクの削除に成功したとき
			// 結果画面の表示用にリクエストスコープへ移し、セッションからは削除する
			request.setAttribute("task", deleteTask);
			session.removeAttribute("task");
			forwardPath = "WEB-INF/jsp/deleteTaskOK.jsp";
		} else {
			// タスクの削除に失敗したとき
			forwardPath = "WEB-INF/jsp/deleteTaskNG.jsp";
		}

		RequestDispatcher dispatcher = request.getRequestDispatcher(forwardPath);
		dispatcher.forward(request, response);
	}

	/**
	 * parseTaskIdメソッド
	 * リクエストパラメータのタスクIDを数値に変換する
	 * @param taskIdParam タスクID（文字列）
	 * @return タスクID（無い、または数字でない場合はnull）
	 */
	private Integer parseTaskId(String taskIdParam) {
		if (taskIdParam == null) {
			return null;
		}
		try {
			return Integer.valueOf(taskIdParam);
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
