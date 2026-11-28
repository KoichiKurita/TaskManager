/**
 * EditUserIdServlet.java
 * ログイン中のユーザーが、自分のユーザIDを変更するコントローラクラス
 *
 * 流れ
 *   1. GET  ?action=input：入力画面（editUserIdForm.jsp）を表示する
 *   2. POST action=edit  ：入力チェック・本人確認・重複の確認をして、ユーザIDを変更する
 *
 * 安全のために
 *   ・今のパスワードの入力を必須にする（本人確認）。照合には、ログインと同じ試行回数の制限を使う
 *   ・新しいユーザIDは、新規登録と同じ入力チェックを通す。すでに使われているユーザIDは使えない
 *   ・users と tasks のユーザIDを、1つのトランザクションで書き換える（UsersDAO.changeUserId）
 *   ・変更の後は、セッションIDとCSRFトークンを新しくする（ログインしているユーザーが変わったのと同じ扱い）
 */
package servlet;

import java.io.IOException;
import java.util.ArrayList;

import javax.servlet.RequestDispatcher;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dao.UsersDAO;
import dao.UsersDAO.ChangeUserIdResult;
import filter.CsrfTokenFilter;
import model.ClientIp;
import model.EditUserIdCheckLogic;
import model.EscapeCharacterLogic;
import model.LoginAttemptLimiter;
import model.LoginLogic;
import model.User;

@WebServlet("/EditUserIdServlet")
public class EditUserIdServlet extends HttpServlet {
	private static final long serialVersionUID = 1L;

	// ログを出力する（出力先や形式は src/main/resources/logback.xml で設定する）
	private static final Logger log = LoggerFactory.getLogger(EditUserIdServlet.class);

	private static final String FORM_PAGE = "WEB-INF/jsp/editUserIdForm.jsp";

	/**
	 * doGetメソッド
	 * 入力画面を表示する
	 */
	@Override
	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		String action = request.getParameter("action");

		if ("input".equals(action)) {
			forward(request, response, FORM_PAGE);
		} else if ("edit".equals(action)) {
			// この操作はPOSTでのみ受け付ける（GETでデータを変更しない。CSRF対策）
			response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
		} else {
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
		}
	}

	/**
	 * doPostメソッド
	 * 入力チェック・本人確認・重複の確認をして、ユーザIDを変更する
	 */
	@Override
	protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		if (!"edit".equals(request.getParameter("action"))) {
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}

		HttpSession session = request.getSession();
		String currentUserId = ((User) session.getAttribute("user")).getUserId();
		String newUserId = request.getParameter("new-user-ID");
		String clientIp = ClientIp.of(request);

		// 入力した新しいユーザIDを、エラーのときに入力欄に戻す（JSPで c:out を使ってエスケープして表示する）
		request.setAttribute("newUserId", newUserId);

		// 1. 新しいユーザIDの入力チェック（DBを使わない部分）
		ArrayList<String> errorMessages = new EditUserIdCheckLogic().execute(currentUserId, newUserId);
		if (!errorMessages.isEmpty()) {
			showErrors(request, response, errorMessages);
			return;
		}

		// 2. 本人確認（パスワードの失敗が続いていれば、照合せずに断る）
		LoginAttemptLimiter limiter = LoginAttemptLimiter.getInstance();
		long lockSeconds = limiter.remainingLockSeconds(currentUserId, clientIp);
		if (lockSeconds > 0) {
			log.warn("ユーザーIDの変更：パスワードの失敗が続いているため拒否しました：user={} ip={}", currentUserId, clientIp);
			errorMessages.add("※パスワードの入力の失敗が続いたため、一時的に受け付けを止めています。約"
					+ ((lockSeconds + 59) / 60) + "分後に、もう一度お試しください。");
			showErrors(request, response, errorMessages);
			return;
		}
		String passWord = new EscapeCharacterLogic().execute(request.getParameter("pass-word"));
		if (!new LoginLogic().execute(new User(currentUserId, passWord))) {
			limiter.recordFailure(currentUserId, clientIp);
			log.warn("ユーザーIDの変更：パスワードが違います：user={} ip={}", currentUserId, clientIp);
			errorMessages.add("※パスワードが誤っております。");
			showErrors(request, response, errorMessages);
			return;
		}
		limiter.recordSuccess(currentUserId);

		// 3. すでに使われていないか（大文字・小文字だけの変更なら、自分自身なので確認しない）
		UsersDAO dao = new UsersDAO();
		if (EditUserIdCheckLogic.needsDuplicateCheck(currentUserId, newUserId) && dao.checkUser(newUserId)) {
			errorMessages.add("※このユーザIDは、すでに使われています。");
			showErrors(request, response, errorMessages);
			return;
		}

		// 4. users と tasks のユーザIDを、1つのトランザクションで書き換える
		ChangeUserIdResult result = dao.changeUserId(currentUserId, newUserId);
		if (result == ChangeUserIdResult.DUPLICATE) {
			// 3の確認の後に、ほかの人が同じユーザIDで登録した場合
			errorMessages.add("※このユーザIDは、すでに使われています。");
			showErrors(request, response, errorMessages);
			return;
		}
		if (result == ChangeUserIdResult.NOT_FOUND) {
			response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
			return;
		}

		// 5. ログインしているユーザーが変わったので、セッションIDとCSRFトークンを新しくする
		request.changeSessionId();
		CsrfTokenFilter.regenerateToken(session);
		session.setAttribute("user", new User(newUserId));

		forward(request, response, "WEB-INF/jsp/editUserIdOK.jsp");
	}

	private static void showErrors(HttpServletRequest request, HttpServletResponse response, ArrayList<String> errorMessages)
			throws ServletException, IOException {
		request.setAttribute("errorMessages", errorMessages);
		forward(request, response, FORM_PAGE);
	}

	private static void forward(HttpServletRequest request, HttpServletResponse response, String path)
			throws ServletException, IOException {
		RequestDispatcher dispatcher = request.getRequestDispatcher(path);
		dispatcher.forward(request, response);
	}
}
