<%-- 
	taskMenu.jsp
	タスク管理のメニューページのViewファイル
 --%>
 
<%--
	jspファイルにおけるcssファイルの読み込みについて
	参考サイト：
	https://code-examples-ja.hateblo.jp/entry/2015/01/07/JSP%E3%81%A7WEB-INF%E4%BB%A5%E4%B8%8B%E3%81%AEcss%E3%83%95%E3%82%A1%E3%82%A4%E3%83%AB%E3%82%84JavaScript%E3%82%92%E5%8F%96%E3%82%8A%E8%BE%BC%E3%82%80
--%>
 
<%@ page language="java" contentType="text/html; charset=UTF-8"
    pageEncoding="UTF-8"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fmt" uri="http://java.sun.com/jsp/jstl/fmt"%>

<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<title>タスク管理メニュー - タスク管理アプリ</title>
<link rel="stylesheet" href="${pageContext.request.contextPath}/css/style.css">
</head>
<body>

	<h1>タスク管理アプリ タスク管理メニュー</h1>
	
	<p><c:out value="${user.userId}" />さん、ログイン中</p>
	
	<%-- 今日の日付を取得 --%>
	<jsp:useBean id="today" class="java.util.Date" />
	<p>本日は<fmt:formatDate value="${today}" pattern="yyyy年MM月dd日"/>です。</p>
	
	<br>
	
	<h2>タスク一覧</h2>
	
	<%-- 並び替え・絞り込み（データを変更しないので GET で送る。条件がURLに入るので、ブックマークもできる） --%>
	<form action="TaskMenuServlet" method="get">
		<%-- キーワード（タスク名・タスク内容に含むもの。#70）。入力された値は c:out でエスケープして戻す --%>
		<label>キーワード：
			<input type="search" name="keyword" value="<c:out value="${query.keyword}" />" maxlength="50" placeholder="タスク名・内容">
		</label>
		<label>並び順：
			<select name="sort">
				<c:forEach var="option" items="${sortOptions}">
					<option value="${option.key}" ${option.key == query.sort ? 'selected' : ''}><c:out value="${option.value}" /></option>
				</c:forEach>
			</select>
		</label>
		<label>状態：
			<select name="status">
				<c:forEach var="option" items="${statusOptions}">
					<option value="${option.key}" ${option.key == query.status ? 'selected' : ''}><c:out value="${option.value}" /></option>
				</c:forEach>
			</select>
		</label>
		<label>優先度：
			<select name="priority">
				<c:forEach var="option" items="${priorityOptions}">
					<option value="${option.key}" ${option.key == query.priority ? 'selected' : ''}><c:out value="${option.value}" /></option>
				</c:forEach>
			</select>
		</label>
		<button type="submit">表示</button>
		<a href="TaskMenuServlet">条件を元に戻す</a>
	</form>
	
	<%-- 件数とページ（#20） --%>
	<p>
		全<c:out value="${pagination.totalCount}" />件
		<c:if test="${pagination.totalCount > 0}">
			中 <c:out value="${pagination.from}" />〜<c:out value="${pagination.to}" />件目を表示
			（<c:out value="${pagination.page}" /> / <c:out value="${pagination.totalPages}" />ページ）
		</c:if>
	</p>
	
	<c:if test="${empty taskList}">
		<p>条件に合うタスクはありません。</p>
		<c:if test="${not empty query.keyword}">
			<p>キーワード「<c:out value="${query.keyword}" />」を含むタスクが見つかりませんでした。</p>
		</c:if>
	</c:if>
	
	<table border="1">
		<tr>
			<th>状態</th>
			<th>タスク名</th>
			<th>タスク内容</th>
			<th>期限</th>
			<th>残り日数</th>
			<th>優先度</th>
			<th>編集</th>
			<th>削除</th>
		</tr>
		
		<c:forEach var="task" items="${taskList}">
			<%-- 完了したタスクは、灰色で表示する --%>
			<%-- 色は style.css の .task-completed で指定する（style属性にEL式を書くと、VS CodeがCSSの誤りとして表示するため） --%>
			<tr class="${task.completed ? 'task-completed' : ''}">
				<%-- 完了／未完了の切り替え（データを変更する操作なので、POSTで送り、CSRF対策のトークンを付ける） --%>
				<td align="center">
					<form action="CompleteTaskServlet" method="post" style="display: inline;">
						<input type="hidden" name="taskId" value="${task.taskId}">
						<input type="hidden" name="completed" value="${!task.completed}">
						<input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
						<%-- 切り替えた後に、同じ条件・ページの一覧へ戻るため（#20） --%>
						<input type="hidden" name="sort" value="${query.sort}">
						<input type="hidden" name="status" value="${query.status}">
						<input type="hidden" name="priority" value="${query.priority}">
						<input type="hidden" name="keyword" value="<c:out value="${query.keyword}" />">
						<input type="hidden" name="page" value="${pagination.page}">
						<c:choose>
							<c:when test="${task.completed}">完了<br><button type="submit">未完了に戻す</button></c:when>
							<c:otherwise>未完了<br><button type="submit">完了にする</button></c:otherwise>
						</c:choose>
					</form>
				</td>
				<td><c:out value="${task.title}" /></td>
				<td><c:out value="${task.contents}" /></td>
				<td align="center"><fmt:formatDate value="${task.deadline}" pattern="yyyy年MM月dd日"/></td>
				
				<c:choose>
					<%-- 完了したタスクは、残り日数を表示しない --%>
					<c:when test="${task.completed}">
						<td align="center">－</td>
					</c:when>
					<c:when test="${5 <= task.daysLeft && task.daysLeft <= 10 }">
						<td align="center" style="color: white; background-color: orange;"><c:out value="${task.daysLeft}" />日</td>
					</c:when>
					<c:when test="${0 <= task.daysLeft && task.daysLeft <= 5 }">
						<td align="center" style="color: white; background-color: red;"><c:out value="${task.daysLeft}" />日</td>
					</c:when>
					<c:when test="${task.daysLeft < 0}">
						<td align="center" style="color: white; background-color: blue;"><c:out value="${task.daysLeft}" />日</td>
					</c:when>
					<c:otherwise>
						<td align="center"><c:out value="${task.daysLeft}" />日</td>
					</c:otherwise>
				</c:choose>
				
				<c:choose>
					<c:when test="${task.priority == 'high'}">
						<td align="center" style="color: white; background-color: red;">高</td>
					</c:when>
					<c:when test="${task.priority == 'middle'}">
						<td align="center" style="color: white; background-color: orange;">中</td>
					</c:when>
					<c:otherwise>
						<td align="center" style="color: white; background-color: blue;">低</td>
					</c:otherwise>
				</c:choose>
					
				<td><button id="edit-btn" class="task-contorol-btn" onclick="location.href='EditTaskServlet?action=input&taskId=${task.taskId}'">編集</button></td>
				<td><button id="delete-btn" class="task-contorol-btn" onclick="location.href='DeleteTaskServlet?action=confirm&taskId=${task.taskId}'">削除</button></td>
			</tr>
		</c:forEach>
	</table>
	
	<%-- ページ移動（並び替え・絞り込みの条件を引き継ぐ。#20） --%>
	<c:if test="${pagination.totalPages > 1}">
		<p class="pagination">
			<c:if test="${pagination.hasPrevious}">
				<a href="TaskMenuServlet?${query.queryString}&page=${pagination.page - 1}">&lt; 前へ</a>
			</c:if>
			<c:forEach var="number" items="${pagination.pageNumbers}">
				<c:choose>
					<c:when test="${number == pagination.page}"><strong><c:out value="${number}" /></strong></c:when>
					<c:otherwise><a href="TaskMenuServlet?${query.queryString}&page=${number}"><c:out value="${number}" /></a></c:otherwise>
				</c:choose>
			</c:forEach>
			<c:if test="${pagination.hasNext}">
				<a href="TaskMenuServlet?${query.queryString}&page=${pagination.page + 1}">次へ &gt;</a>
			</c:if>
		</p>
	</c:if>
	
	<br>
	
	<h2>タスクの登録</h2>
	<button id="add-btn" class="task-contorol-btn" onclick="location.href='AddTaskServlet?action=input'">登録</button><br>
	
	<br><br>
	
	<p><a href="MainMenuServlet">メインメニューへ戻る</a></p>
	<p><a href="UserMenuServlet">ユーザ管理メニューへ</a></p>
	
	<button onclick="location.href='LogoutServlet?action=confirm'">ログアウト</button>
	
	<%-- フッター  --%>
	<jsp:include page="footer.jsp"></jsp:include>
</body>
</html>
