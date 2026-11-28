/**
 * AddTaskServlet.java
 * タスクの追加を処理するコントロールクラス
 * Getリクエストを受けると、タスク入力画面を表示する
 * Postリクエストを受けると、入力されたタスク情報を検証して確認画面を表示する。
 * 確認画面の「登録」ボタン（action=register）のPostリクエストでは、タスクを登録する
 *
 * データを変更する操作（登録）は、POSTでのみ受け付ける（CSRF対策）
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

import model.AddTaskLogic;
import model.InputTaskCheckLogic;
import model.Task;
import model.User;

@WebServlet("/AddTaskServlet")
public class AddTaskServlet extends HttpServlet {
	private static final long serialVersionUID = 1L;

	// ログを出力する（出力先や形式は src/main/resources/logback.xml で設定する）
	private static final Logger log = LoggerFactory.getLogger(AddTaskServlet.class);

	/**
	 * doGetメソッド
	 * タスク入力画面にフォワードする
	 * @see HttpServlet#doGet(HttpServletRequest request, HttpServletResponse response)
	 */
	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		// 動作を決定するリクエストパラメータを取得
		String action = request.getParameter("action");

		if ("input".equals(action)) {
			// タスク入力をリクエストしたとき
			RequestDispatcher dispatcher = request.getRequestDispatcher("WEB-INF/jsp/addTaskForm.jsp");
			dispatcher.forward(request, response);

		} else if ("register".equals(action)) {
			// 登録はPOSTでのみ受け付ける（GETでデータを変更しない）
			response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);

		} else {
			// actionが無い、または想定外の値の場合
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
		}
	}

	/**
	 * doPostメソッド
	 * 確認画面の「登録」ボタンの場合はタスクを登録する。
	 * それ以外（入力画面からの送信）の場合は、入力されたタスク情報を検証し、検証結果に応じて遷移先を変える。
	 * @see HttpServlet#doPost(HttpServletRequest request, HttpServletResponse response)
	 */
	protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		// 確認画面の「登録」ボタンの場合
		if ("register".equals(request.getParameter("action"))) {
			registerTask(request, response);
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

		// セッションスコープに保存されたユーザ情報を取得
		HttpSession session = request.getSession();
		User loginUser = (User)session.getAttribute("user");

		// タスクを生成（ユーザIDはセッションのログインユーザーから設定する）
		Task task = new Task(loginUser.getUserId(), title, contents, dateDeadline, priority);

		// タスク名の入力チェックを行う
		InputTaskCheckLogic iptTskChkBo = new InputTaskCheckLogic();
		ArrayList<String> errorMessages = iptTskChkBo.execute(task);

		// フォワード先
		String forwardPath = null;

		if (errorMessages.size() != 0) {
			// 入力チェックでエラーがある場合（エラーメッセージがある場合）
			request.setAttribute("errorMessages", errorMessages);
			forwardPath = "WEB-INF/jsp/addTaskForm.jsp";
		} else {
			// 入力チェックでエラーがない場合
			forwardPath = "WEB-INF/jsp/addTaskConfirm.jsp";
		}

		// セッションスコープにタスク情報を保存
		session.setAttribute("task", task);

		// 遷移先へフォワード
		RequestDispatcher dispatcher = request.getRequestDispatcher(forwardPath);
		dispatcher.forward(request, response);
	}

	/**
	 * registerTaskメソッド
	 * 確認画面で確認したタスク（セッションに保存したもの）を登録する
	 */
	private void registerTask(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {

		// セッションスコープに保存されたタスク情報を取得
		HttpSession session = request.getSession();
		Task registerTask = (Task)session.getAttribute("task");

		if (registerTask == null) {
			// 確認画面を経由していない、または登録済み（画面の再読み込みによる二重送信など）
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}

		// タスクを登録
		AddTaskLogic addTskLgcBo = new AddTaskLogic();
		boolean result = addTskLgcBo.execute(registerTask);

		String forwardPath;
		if (result) {
			// タスクの登録に成功したとき
			// 結果画面の表示用にリクエストスコープへ移し、セッションからは削除する（二重登録の防止）
			request.setAttribute("task", registerTask);
			session.removeAttribute("task");
			forwardPath = "WEB-INF/jsp/addTaskOK.jsp";
		} else {
			// タスクの登録に失敗したとき
			forwardPath = "WEB-INF/jsp/addTaskNG.jsp";
		}

		RequestDispatcher dispatcher = request.getRequestDispatcher(forwardPath);
		dispatcher.forward(request, response);
	}
}
