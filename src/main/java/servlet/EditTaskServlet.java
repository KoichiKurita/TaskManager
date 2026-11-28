/**
 * EditTaskServlet.java
 * タスクの編集を処理するコントロールクラス
 * Getリクエストを受けると、タスク入力画面と入力確認画面を表示する
 * Postリクエストを受けると、入力されたタスク情報を検証し、遷移する
 *
 * 認可（アクセス制御）について
 *   ・ログインユーザーのユーザIDは、必ずセッションから取得する（リクエストの値は信用しない）
 *   ・タスクの取得・更新は、ログインユーザーが所有するタスクに限定する（DAOのSQLで user_id を条件にする）
 *   ・他のユーザーのタスクIDを指定された場合は、404（見つからない）を返す
 *     （403を返すと「そのIDのタスクが存在する」ことを相手に教えてしまうため）
 */
package servlet;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;

import javax.servlet.RequestDispatcher;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import model.EditTaskLogic;
import model.EscapeCharacterLogic;
import model.GetTaskLogic;
import model.InputTaskCheckLogic;
import model.Task;
import model.User;

@WebServlet("/EditTaskServlet")
public class EditTaskServlet extends HttpServlet {
	private static final long serialVersionUID = 1L;

	/**
	 * doGetメソッド
	 * リクエストパラメータに応じて、タスク入力画面とタスク登録完了画面にフォワードする
	 * @see HttpServlet#doGet(HttpServletRequest request, HttpServletResponse response)
	 */
	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		// フォワード先
		String forwardPath = null;

		// 動作を決定するリクエストパラメータを取得
		String action = request.getParameter("action");

		// セッションスコープからログインユーザーと、編集中のタスクを取得する
		HttpSession session = request.getSession();
		User loginUser = (User)session.getAttribute("user");
		Task task = (Task)session.getAttribute("task");

		if ("input".equals(action)) {
			// タスクの入力をリクエストしたとき

			String taskIdParam = request.getParameter("taskId");

			if (taskIdParam != null) {
				// タスク一覧の「編集」ボタンから来た場合（タスクIDが指定されている）
				// → 指定されたタスクを、ログインユーザーの所有に限定して取得し直す

				Integer taskId = parseTaskId(taskIdParam);
				if (taskId == null) {
					// タスクIDが数字でない場合
					response.sendError(HttpServletResponse.SC_BAD_REQUEST);
					return;
				}

				GetTaskLogic getTskLgcBo = new GetTaskLogic();
				task = getTskLgcBo.execute(taskId, loginUser.getUserId());

				if (task == null) {
					// 存在しない、または他のユーザーのタスクの場合
					response.sendError(HttpServletResponse.SC_NOT_FOUND);
					return;
				}

				// タスクをセッションスコープに保存
				session.setAttribute("task", task);

			} else if (task == null) {
				// 確認画面から「入力画面に戻る」で来たのに、編集中のタスクが無い場合
				response.sendError(HttpServletResponse.SC_BAD_REQUEST);
				return;
			}

			// タスク入力フォーム(editTaskForm.jsp)をフォワード先に指定
			forwardPath = "WEB-INF/jsp/editTaskForm.jsp";

		} else if ("register".equals(action)) {
			// タスク登録をリクエストしたとき

			if (task == null) {
				// 編集中のタスクが無い場合（確認画面を経由していない）
				response.sendError(HttpServletResponse.SC_BAD_REQUEST);
				return;
			}

			// 編集されたタスクを登録する（ログインユーザーが所有するタスクのみ更新される）
			EditTaskLogic edtTskLgcBo = new EditTaskLogic();
			boolean result = edtTskLgcBo.execute(task, loginUser.getUserId());

			if (result) {
				// タスクの登録に成功したとき
				forwardPath = "WEB-INF/jsp/editTaskOK.jsp";
			} else {
				// タスクの登録に失敗したとき
				forwardPath = "WEB-INF/jsp/editTaskNG.jsp";
			}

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
	 * 入力されたタスク情報を検証する。検証結果に応じて遷移先を変える。
	 * @see HttpServlet#doPost(HttpServletRequest request, HttpServletResponse response)
	 */
	protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		// セッションスコープから編集前のタスクとログインユーザーを取得
		HttpSession session = request.getSession();
		Task beforeEditTask = (Task)session.getAttribute("task");
		User loginUser = (User)session.getAttribute("user");

		if (beforeEditTask == null) {
			// 編集中のタスクが無い場合（入力画面を経由していない）
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}

		// postされたタスク名、タスク内容、期限、優先度を取得
		String title = request.getParameter("title");
		String contents = request.getParameter("contents");
		String strDeadline = request.getParameter("deadline");
		String priority = request.getParameter("priority");

		// タイトル, コンテンツに含まれるHTML特殊文字をエスケープする
		EscapeCharacterLogic ecpCharLgcBo = new EscapeCharacterLogic();
		title = ecpCharLgcBo.execute(title);
		contents = ecpCharLgcBo.execute(contents);

		// deadlineをDate型へ変換
		Date dateDeadline = null;
		try {
			SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
			dateDeadline = f.parse(strDeadline);
		} catch (Exception e) {
			System.out.println("文字列からDate型への変換で例外が発生");
			e.printStackTrace();
		}

		// タスクを生成（ユーザIDはリクエストではなく、セッションのログインユーザーから設定する）
		Task newTask = new Task(beforeEditTask.getTaskId(), loginUser.getUserId(), title, contents, dateDeadline, priority);

		// タスクの入力チェックを行う
		InputTaskCheckLogic iptTskChkBo = new InputTaskCheckLogic();
		ArrayList<String> errorMessages = iptTskChkBo.execute(newTask);

		// フォワード先
		String forwardPath = null;

		if (errorMessages.size() != 0) {
			// 入力チェックでエラーがある場合（エラーメッセージがある場合）
			request.setAttribute("errorMessages", errorMessages);
			forwardPath = "WEB-INF/jsp/editTaskForm.jsp";
		} else {
			// 入力チェックでエラーがない場合
			forwardPath = "WEB-INF/jsp/editTaskConfirm.jsp";
		}

		// セッションスコープにタスク情報を保存
		session.setAttribute("task", newTask);

		// 遷移先へフォワード
		RequestDispatcher dispatcher = request.getRequestDispatcher(forwardPath);
		dispatcher.forward(request, response);
	}

	/**
	 * parseTaskIdメソッド
	 * リクエストパラメータのタスクIDを数値に変換する
	 * @param taskIdParam タスクID（文字列）
	 * @return タスクID（数字でない場合はnull）
	 */
	private Integer parseTaskId(String taskIdParam) {
		try {
			return Integer.valueOf(taskIdParam);
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
