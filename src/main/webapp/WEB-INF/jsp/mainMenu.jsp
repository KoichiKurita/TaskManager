<%-- 
	mainMenu.jsp
	メインメニューページのViewファイル
 --%>
 
<%@ page language="java" contentType="text/html; charset=UTF-8"
    pageEncoding="UTF-8"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fmt" uri="http://java.sun.com/jsp/jstl/fmt" %>

<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<title>メインメニュー - タスク管理アプリ</title>
<link rel="stylesheet" href="${pageContext.request.contextPath}/css/style.css">
</head>
<body>
	<h1>タスク管理アプリ メインメニュー</h1>
	
	<p><c:out value="${user.userId}" />さん、ログイン中</p>
	
	<ul>
		<li><a href="TaskMenuServlet">タスク管理</a></li>
		<li><a href="UserMenuServlet">ユーザ管理</a></li>
	</ul>
	
	<%-- 期限切れ・期限が近い未完了のタスク（#71） --%>
	<h2>期限が近いタスク</h2>
	<c:choose>
		<%-- empty はEL式の予約語（${empty x} の演算子）なので、プロパティ名には使えない。nothingDue にしている --%>
		<c:when test="${dueSummary.nothingDue}">
			<p>期限切れのタスクと、<c:out value="${dueSummary.soonDays}" />日以内に期限が来るタスクはありません。</p>
		</c:when>
		<c:otherwise>
			<c:if test="${dueSummary.overdueCount > 0}">
				<p class="due-overdue">期限切れ：<c:out value="${dueSummary.overdueCount}" />件</p>
				<ul id="overdue-tasks">
					<c:forEach var="task" items="${dueSummary.overdue}">
						<li><fmt:formatDate value="${task.deadline}" pattern="M月d日" />　<c:out value="${task.title}" />（<c:out value="${-task.daysLeft}" />日超過）</li>
					</c:forEach>
				</ul>
				<c:if test="${dueSummary.overdueHidden > 0}">
					<p>ほか<c:out value="${dueSummary.overdueHidden}" />件</p>
				</c:if>
			</c:if>
			<c:if test="${dueSummary.dueSoonCount > 0}">
				<p class="due-soon"><c:out value="${dueSummary.soonDays}" />日以内：<c:out value="${dueSummary.dueSoonCount}" />件</p>
				<ul id="due-soon-tasks">
					<c:forEach var="task" items="${dueSummary.dueSoon}">
						<li><fmt:formatDate value="${task.deadline}" pattern="M月d日" />　<c:out value="${task.title}" />（<c:choose><c:when test="${task.daysLeft == 0}">今日まで</c:when><c:otherwise>あと<c:out value="${task.daysLeft}" />日</c:otherwise></c:choose>）</li>
					</c:forEach>
				</ul>
				<c:if test="${dueSummary.dueSoonHidden > 0}">
					<p>ほか<c:out value="${dueSummary.dueSoonHidden}" />件</p>
				</c:if>
			</c:if>
			<p><a href="TaskMenuServlet?sort=deadline_asc&status=incomplete">未完了のタスクを、期限が近い順に見る</a></p>
		</c:otherwise>
	</c:choose>
	
	<button onclick="location.href='LogoutServlet?action=confirm'">ログアウト</button>
	
	<%-- フッター  --%>
	<jsp:include page="footer.jsp"></jsp:include>
</body>
</html>
