/**
 * EditTaskServlet.java
 * タスクの編集を処理するコントロールクラス
 * Getリクエストを受けると、タスク入力画面を表示する
 * Postリクエストを受けると、入力されたタスク情報を検証して確認画面を表示する。
 * 確認画面の「登録」ボタン（action=register）のPostリクエストでは、タスクを更新する
 *
 * データを変更する操作（更新）は、POSTでのみ受け付ける（CSRF対策）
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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import model.EditTaskLogic;
import model.GetTaskLogic;
import model.InputTaskCheckLogic;
import model.Task;
import model.User;

@WebServlet("/EditTaskServlet")
public class EditTaskServlet extends HttpServlet {
	private static final long serialVersionUID = 1L;

	// ログを出力する（出力先や形式は src/main/resources/logback.xml で設定する）
	private static final Logger log = LoggerFactory.getLogger(EditTaskServlet.class);

	/**
	 * doGetメソッド
	 * タスク入力画面にフォワードする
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
			// 更新はPOSTでのみ受け付ける（GETでデータを変更しない）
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
	 * 確認画面の「登録」ボタンの場合はタスクを更新する。
	 * それ以外（入力画面からの送信）の場合は、入力されたタスク情報を検証し、検証結果に応じて遷移先を変える。
	 * @see HttpServlet#doPost(HttpServletRequest request, HttpServletResponse response)
	 */
	protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		// 確認画面の「登録」ボタンの場合
		if ("register".equals(request.getParameter("action"))) {
			registerTask(request, response);
			return;
		}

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

		// タスク名・タスク内容は、HTML特殊文字をエスケープせずに、入力のまま保存する（#78）
		// 画面に出すときに、JSPの <c:out> でエスケープする（XSS対策は「出力するとき」に行う）
		// 以前は保存の前にもエスケープしていたため、表示で二重にエスケープされ、編集するたびに崩れていた
		// （パラメータが無い場合は、空文字にする）
		title = (title == null) ? "" : title;
		contents = (contents == null) ? "" : contents;

		// deadlineをDate型へ変換
		Date dateDeadline = null;
		try {
			SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
			dateDeadline = f.parse(strDeadline);
		} catch (Exception e) {
			// 期限が未入力・日付として正しくないときは、null のまま（InputTaskCheckLogic でエラーにする）
			log.debug("期限を日付に変換できませんでした（未入力または形式の誤り）");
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
	 * registerTaskメソッド
	 * 確認画面で確認したタスク（セッションに保存したもの）で、ログインユーザーのタスクを更新する
	 */
	private void registerTask(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		HttpSession session = request.getSession();
		User loginUser = (User)session.getAttribute("user");
		Task task = (Task)session.getAttribute("task");

		if (task == null) {
			// 確認画面を経由していない、または更新済み（画面の再読み込みによる二重送信など）
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}

		// 編集されたタスクを登録する（ログインユーザーが所有するタスクのみ更新される）
		EditTaskLogic edtTskLgcBo = new EditTaskLogic();
		boolean result = edtTskLgcBo.execute(task, loginUser.getUserId());

		String forwardPath;
		if (result) {
			// タスクの更新に成功したとき
			// 結果画面の表示用にリクエストスコープへ移し、セッションからは削除する（二重送信の防止）
			request.setAttribute("task", task);
			session.removeAttribute("task");
			forwardPath = "WEB-INF/jsp/editTaskOK.jsp";
		} else {
			// タスクの更新に失敗したとき
			forwardPath = "WEB-INF/jsp/editTaskNG.jsp";
		}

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
