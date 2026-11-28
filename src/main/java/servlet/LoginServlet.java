/**
 * LoginServlet.java
 * Getリクエストを受けると、ログイン画面を表示するコントローラクラス
 * Postリクエストを受けると、ユーザ情報を認証する
 *
 * セッション固定攻撃（Session Fixation）への対策
 *   ログインに成功したら、セッションIDを新しいものに変更する（request.changeSessionId()）。
 *   攻撃者がログイン前のセッションIDを相手に使わせても、ログイン後はそのIDでは成りすませない。
 *
 * パスワードの総当たりへの対策
 *   ログインの失敗が続いたユーザーID・IPアドレスは、一時的にログインを制限する（LoginAttemptLimiter）。
 *   制限中は、パスワードの照合をせずに、HTTPステータス 429（Too Many Requests）を返す。
 */
package servlet;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;

import javax.servlet.RequestDispatcher;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import filter.CsrfTokenFilter;

import model.ClientIp;
import model.EscapeCharacterLogic;
import model.InputIdCheckLogic;
import model.InputPwCheckLogic;
import model.LoginAttemptLimiter;
import model.LoginLogic;
import model.User;

/**
 * Servlet implementation class LoginServlet
 */
@WebServlet("/LoginServlet")
public class LoginServlet extends HttpServlet {
	private static final long serialVersionUID = 1L;

	// ログを出力する（出力先や形式は src/main/resources/logback.xml で設定する）
	private static final Logger log = LoggerFactory.getLogger(LoginServlet.class);
       
    /**
     * コンストラクタ
     * @see HttpServlet#HttpServlet()
     */
    public LoginServlet() {
        super();
        // TODO Auto-generated constructor stub
    }

	/**
	 * doGetメソッド
	 * ログイン画面(loginForm.jsp)へフォワードする
	 * @see HttpServlet#doGet(HttpServletRequest request, HttpServletResponse response)
	 */
	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		// TODO Auto-generated method stub
		
		// loginForm.jspへフォワード
		RequestDispatcher dispatcher = request.getRequestDispatcher("WEB-INF/jsp/loginForm.jsp");
		dispatcher.forward(request, response);
	}

	/**
	 * doPostメソッド
	 * 入力されたユーザID、パスワードを検証する。検証結果に応じて遷移先を変える。
	 * @see HttpServlet#doPost(HttpServletRequest request, HttpServletResponse response)
	 */
	protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		// TODO Auto-generated method stub
		
		// postされたユーザID, パスワードを取得
		String userId = request.getParameter("user-ID");
		String passWord = request.getParameter("pass-word");
		
		// パスワードの入力チェックは、エスケープする前の値で行う
		// （エスケープすると & が &amp; の5文字になるなど、文字数が変わってしまうため。#45）
		// ハッシュ化は、今までどおりエスケープした後の値で行う（保存済みのハッシュ値と照合できるように）
		InputPwCheckLogic iptPwChkLgcBo = new InputPwCheckLogic();
		ArrayList<String> pwErrorMessageList = iptPwChkLgcBo.execute(passWord);
		
		// ユーザID, パスワードに含まれるHTML特殊文字をエスケープする
		EscapeCharacterLogic ecpCharLgcBo = new EscapeCharacterLogic();
		userId = ecpCharLgcBo.execute(userId);
		passWord = ecpCharLgcBo.execute(passWord);
		
		// ユーザを生成
		User user = new User(userId, passWord);
		
		// ユーザID, パスワードの入力チェックを行う		
		InputIdCheckLogic iptIdChkLgcBo = new InputIdCheckLogic();
		ArrayList<String> idErrorMessageList = iptIdChkLgcBo.execute(user.getUserId());

		
		HashMap<String, ArrayList<String>> errorMessageMap = new HashMap<>();
		errorMessageMap.put("userId" ,idErrorMessageList);
		errorMessageMap.put("passWord", pwErrorMessageList);
		
		// フォワード先
		String forwardPath = null;
		
		// 入力チェックでエラーがない場合にのみデータベースでの検索を行い、処理のオーバーヘッドを減少させる
		if (errorMessageMap.get("userId").size() != 0 || errorMessageMap.get("passWord").size() != 0) {
			// 入力チェックでエラーがある場合（エラーメッセージがある場合）
			
			// リクエストスコープにエラーメッセージを保存
			request.setAttribute("errorMessageMap", errorMessageMap);
			
			// リクエストスコープにユーザ情報を保存する
			request.setAttribute("loginUser", user);
			
			// loginForm.jspをフォワード先へ指定
			forwardPath = "WEB-INF/jsp/loginForm.jsp";
		
		} else {
			// 入力チェックでエラーがない場合（エラーメッセージがない場合）
			
			// ログインの失敗が続いていないか確認する（ユーザーID単位・IPアドレス単位）
			LoginAttemptLimiter limiter = LoginAttemptLimiter.getInstance();
			String clientIp = ClientIp.of(request);
			long lockSeconds = limiter.remainingLockSeconds(user.getUserId(), clientIp);
			
			// 制限中はパスワードを照合しない（正しいパスワードでもログインさせない）
			boolean resultLogin = false;
			if (lockSeconds == 0) {
				// ログイン処理を実行する
				LoginLogic loginLoginBo = new LoginLogic();
				resultLogin = loginLoginBo.execute(user);
			}
			
			// ログイン処理の結果によって、フォワード先を変える
			if (lockSeconds > 0) {
				// ログインを制限している場合
				log.warn("ログインを制限中のため拒否しました：user={} ip={}", user.getUserId(), clientIp);
				
				// 429 Too Many Requests と、再試行できるまでの秒数を返す
				response.setStatus(429);
				response.setHeader("Retry-After", String.valueOf(lockSeconds));
				
				// エラーメッセージを生成（ユーザーIDが存在するかどうかに関係なく、同じメッセージにする）
				ArrayList<String> LoginErrorMessage = new ArrayList<>();
				LoginErrorMessage.add("※ログインの失敗が続いたため、一時的にログインを制限しています。約"
						+ ((lockSeconds + 59) / 60) + "分後に、もう一度お試しください。");
				errorMessageMap.put("loginError", LoginErrorMessage);
				
				// リクエストスコープにエラーメッセージとユーザ情報を保存する
				request.setAttribute("errorMessageMap", errorMessageMap);
				request.setAttribute("loginUser", user);
				
				// loginForm.jspをフォワード先へ指定
				forwardPath = "WEB-INF/jsp/loginForm.jsp";
				
			} else if (resultLogin) {
				// ログインに成功した場合
				
				// このユーザーIDの失敗の記録を消す
				limiter.recordSuccess(user.getUserId());
				
				// セッションIDを新しいものに変更する（セッション固定攻撃への対策）
				// ログイン前のセッションIDを攻撃者に知られていても、ログイン後のセッションには使えなくなる
				HttpSession session = request.getSession();
				request.changeSessionId();
				
				// CSRFトークンも、ログインを境に新しいものにする
				CsrfTokenFilter.regenerateToken(session);
				
				// セッションスコープにユーザ情報を保存する（平文のパスワードは保存しない）
				session.setAttribute("user", user.withoutPassWord());
				
				// loginOK.jspをフォワード先へ指定
				forwardPath = "WEB-INF/jsp/loginOK.jsp";
				
			} else {
				// ログインに失敗した場合
				
				// 失敗を記録する（上限に達したら、次からログインを制限する）
				limiter.recordFailure(user.getUserId(), clientIp);
				log.warn("ログインに失敗しました：user={} ip={}", user.getUserId(), clientIp);
				
				// エラーメッセージを生成
				ArrayList<String> LoginErrorMessage = new ArrayList<>();
				LoginErrorMessage.add("※ユーザIDまたはパスワードが誤っております。");
				errorMessageMap.put("loginError", LoginErrorMessage);
				
				// リクエストスコープにエラーメッセージを保存
				request.setAttribute("errorMessageMap", errorMessageMap);
				
				// リクエストスコープにユーザ情報を保存する
				request.setAttribute("loginUser", user);
				
				// loginForm.jspをフォワード先へ指定
				forwardPath = "WEB-INF/jsp/loginForm.jsp";
			}
		
		}
		
		// 指定されたページへフォワード
		RequestDispatcher dispatcher = request.getRequestDispatcher(forwardPath);
		dispatcher.forward(request, response);
		
	}

}
