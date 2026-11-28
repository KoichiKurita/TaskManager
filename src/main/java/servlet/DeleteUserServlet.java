/**
 * DeleteUserServlet.java
 * ログイン中のユーザーが、自分のアカウントを削除するコントローラクラス
 *
 * 流れ
 *   1. GET  ?action=confirm：確認画面（deleteUserConfirm.jsp）を表示する。今のパスワードを入力してもらう
 *   2. POST action=delete ：パスワードを照合し、正しければ、ユーザーとそのタスクを削除して、ログアウトする
 *
 * 安全のために
 *   ・削除は取り消せないので、ログイン中でも、今のパスワードの入力を必須にする（本人確認）
 *     （席を外している間に、ほかの人に削除されるのを防ぐ）
 *   ・パスワードの照合には、ログインと同じ試行回数の制限（LoginAttemptLimiter）を使う
 *     （乗っ取られたセッションから、パスワードを総当たりで試されるのを防ぐ）
 *   ・データを変更する操作なので、POSTでだけ受け付ける（CSRFトークンは CsrfTokenFilter が確認する）
 *   ・ログインが必要なページなので、LoginCheckFilter が、ログインしていない人をトップページへ戻す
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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dao.UsersDAO;
import model.ClientIp;
import model.EscapeCharacterLogic;
import model.LoginAttemptLimiter;
import model.LoginLogic;
import model.User;

@WebServlet("/DeleteUserServlet")
public class DeleteUserServlet extends HttpServlet {
	private static final long serialVersionUID = 1L;

	// ログを出力する（出力先や形式は src/main/resources/logback.xml で設定する）
	private static final Logger log = LoggerFactory.getLogger(DeleteUserServlet.class);

	private static final String CONFIRM_PAGE = "WEB-INF/jsp/deleteUserConfirm.jsp";

	/**
	 * doGetメソッド
	 * 確認画面を表示する
	 */
	@Override
	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		String action = request.getParameter("action");

		if ("confirm".equals(action)) {
			forward(request, response, CONFIRM_PAGE);
		} else if ("delete".equals(action)) {
			// この操作はPOSTでのみ受け付ける（GETでデータを変更しない。CSRF対策）
			response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
		} else {
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
		}
	}

	/**
	 * doPostメソッド
	 * パスワードを照合し、正しければユーザーを削除する
	 */
	@Override
	protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		if (!"delete".equals(request.getParameter("action"))) {
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}

		HttpSession session = request.getSession();
		User loginUser = (User) session.getAttribute("user");
		String userId = loginUser.getUserId();
		String clientIp = ClientIp.of(request);

		// パスワードの失敗が続いていれば、照合せずに断る（ログインと同じ制限）
		LoginAttemptLimiter limiter = LoginAttemptLimiter.getInstance();
		long lockSeconds = limiter.remainingLockSeconds(userId, clientIp);
		if (lockSeconds > 0) {
			log.warn("ユーザーの削除：パスワードの失敗が続いているため拒否しました：user={} ip={}", userId, clientIp);
			request.setAttribute("errorMessage", "※パスワードの入力の失敗が続いたため、一時的に受け付けを止めています。約"
					+ ((lockSeconds + 59) / 60) + "分後に、もう一度お試しください。");
			forward(request, response, CONFIRM_PAGE);
			return;
		}

		// 今のパスワードを照合する（ハッシュ化はエスケープした後の値で行っているので、ログインと同じくエスケープする）
		String passWord = new EscapeCharacterLogic().execute(request.getParameter("pass-word"));
		if (!new LoginLogic().execute(new User(userId, passWord))) {
			limiter.recordFailure(userId, clientIp);
			log.warn("ユーザーの削除：パスワードが違います：user={} ip={}", userId, clientIp);
			request.setAttribute("errorMessage", "※パスワードが誤っております。");
			forward(request, response, CONFIRM_PAGE);
			return;
		}
		limiter.recordSuccess(userId);

		// ユーザーとそのタスクを削除する（1つのトランザクション）
		if (!new UsersDAO().deleteUserWithTasks(userId)) {
			// ログイン中のユーザーが見つからない（ほかの画面で削除済み、など）
			response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
			return;
		}

		// ログアウトする（セッションを破棄する）
		session.invalidate();

		forward(request, response, "WEB-INF/jsp/deleteUserOK.jsp");
	}

	private static void forward(HttpServletRequest request, HttpServletResponse response, String path)
			throws ServletException, IOException {
		RequestDispatcher dispatcher = request.getRequestDispatcher(path);
		dispatcher.forward(request, response);
	}
}
