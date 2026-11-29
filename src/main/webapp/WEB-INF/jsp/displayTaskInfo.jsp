<%-- 
	displayTaskInfo.jsp
	タスク情報を表示する共通ファイル
 --%>
 
<%@ page language="java" contentType="text/html; charset=UTF-8"
    pageEncoding="UTF-8"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fmt" uri="http://java.sun.com/jsp/jstl/fmt"%>

<div class="table-scroll"><table class="task-table">
	<tr>
		<th>タスク名</th>
		<th>タスク内容</th>
		<th>期限</th>
		<th>残り日数</th>
		<th>優先度</th>
	</tr>
	
	<tr>
		<td><c:out value="${task.title}" /></td>
		<td><c:out value="${task.contents}" /></td>
		<td class="center"><fmt:formatDate value="${task.deadline}" pattern="yyyy年MM月dd日"/></td>
		
		<c:choose>
			<c:when test="${5 <= task.daysLeft && task.daysLeft <= 10 }">
				<td class="center cell-orange"><c:out value="${task.daysLeft}" />日</td>
			</c:when>
			<c:when test="${0 <= task.daysLeft && task.daysLeft <= 5 }">
				<td class="center cell-red"><c:out value="${task.daysLeft}" />日</td>
			</c:when>
			<c:when test="${task.daysLeft < 0}">
				<td class="center cell-blue"><c:out value="${task.daysLeft}" />日</td>
			</c:when>
			<c:otherwise>
				<td class="center"><c:out value="${task.daysLeft}" />日</td>
			</c:otherwise>
		</c:choose>
			
		<c:choose>
			<c:when test="${task.priority == 'high'}">
				<td class="center cell-red">高</td>
			</c:when>
			<c:when test="${task.priority == 'middle'}">
				<td class="center cell-orange">中</td>
			</c:when>
			<c:otherwise>
				<td class="center cell-blue">低</td>
			</c:otherwise>
		</c:choose>
	</tr>
</table></div>