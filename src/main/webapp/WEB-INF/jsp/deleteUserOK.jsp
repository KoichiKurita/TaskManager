<%--
	deleteUserOK.jsp
	ユーザー削除完了ページのViewファイル（この時点で、セッションは破棄されている）
 --%>

<%@ page language="java" contentType="text/html; charset=UTF-8"
    pageEncoding="UTF-8"%>

<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<%@ include file="/WEB-INF/jsp/commonHead.jspf" %>
<title>ユーザー削除 - タスク管理アプリ</title>
</head>
<body>

	<h1>ユーザー削除完了</h1>

	<p>アカウントと、登録していたタスクを削除しました。ご利用ありがとうございました。</p>

	<p><a href="TopPageServlet">トップページへ</a></p>

	<%-- フッター  --%>
	<jsp:include page="footer.jsp"></jsp:include>

</body>
</html>
