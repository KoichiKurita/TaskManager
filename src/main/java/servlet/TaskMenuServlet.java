/**
 * TaskMenuServlet.java
 * Getリクエストを受けると、タスク管理メニューを表示するコントローラクラス
 */
package servlet;

import java.io.IOException;
import java.util.List;

import javax.servlet.RequestDispatcher;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import model.GetAllTasksLogic;
import model.Pagination;
import model.Task;
import model.TaskQuery;
import model.User;

/**
 * Servlet implementation class TaskMenuServlet
 */
@WebServlet("/TaskMenuServlet")
public class TaskMenuServlet extends HttpServlet {
	private static final long serialVersionUID = 1L;
       
    /**
     * コンストラクタ
     * @see HttpServlet#HttpServlet()
     */
    public TaskMenuServlet() {
        super();
        // TODO Auto-generated constructor stub
    }

	/**
	 * doGetメソッド
	 * タスクメニュー(taskMenu.jsp)へフォワードする
	 * @see HttpServlet#doGet(HttpServletRequest request, HttpServletResponse response)
	 */
	protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
		// TODO Auto-generated method stub
		
		// セッションスコープからユーザー情報を取得
		HttpSession session = request.getSession();
		User loginUser = (User)session.getAttribute("user");
		
		// 並び替え・絞り込み・キーワードの条件を受け取る（選択肢に無い値は、既定の値になる。#19・#70）
		TaskQuery query = TaskQuery.of(request.getParameter("sort"), request.getParameter("status"),
				request.getParameter("priority"), request.getParameter("keyword"));
		request.setAttribute("query", query);
		request.setAttribute("sortOptions", TaskQuery.sortOptions());
		request.setAttribute("statusOptions", TaskQuery.statusOptions());
		request.setAttribute("priorityOptions", TaskQuery.priorityOptions());
		
		// 条件に合うタスクの件数から、表示するページを決める（#20）
		GetAllTasksLogic bo = new GetAllTasksLogic();
		Pagination pagination = Pagination.of(request.getParameter("page"), bo.count(loginUser.getUserId(), query));
		request.setAttribute("pagination", pagination);
		
		// 表示するページのタスクだけを取得し、リクエストスコープに保存する
		// （この画面でだけ使うので、セッションには保存しない）
		List<Task> taskList = bo.execute(loginUser.getUserId(), query, pagination);
		request.setAttribute("taskList", taskList);
		
		// taskMenu.jspへフォワードする
		RequestDispatcher dispatcher = request.getRequestDispatcher("WEB-INF/jsp/taskMenu.jsp");
		dispatcher.forward(request, response);
	}

}
