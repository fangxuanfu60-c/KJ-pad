package com.kejipad.app

import com.kejipad.app.alarm.ClassAlarmScheduler
import com.kejipad.app.data.AppRepository
import com.kejipad.app.edu.EduTlsTrustManager
import com.kejipad.app.edu.QzEduHtmlParser
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.LiveFeedItem
import com.kejipad.app.model.LiveFeedType
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.service.ExtractedKeyAnchor
import com.kejipad.app.service.FloatingCaptionService
import com.kejipad.app.service.LiveLectureAnalyzer
import com.kejipad.app.service.QuestionConfidence
import com.kejipad.app.service.RecordingSessionManager
import com.kejipad.app.service.RecordingUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class QzEduAndLiveAnalyzerTest {

    @Test
    fun parseQzEduWebViewExtractedJson() {
        val mockJsOutput = """
            {
              "term": "2036-2037-1",
              "availableTerms": ["2036-2037-2", "2036-2037-1", "2035-2036-2"],
              "slotsMeta": [
                "1、2节\n(01,02)\n07:40-09:20",
                "3、4节\n(03,04)\n09:45-11:25",
                "5、6节\n(05,06)\n14:30-16:10",
                "7、8节\n(07,08)\n16:35-18:15",
                "9、10、11节\n(09,10,11)\n19:20-21:55"
              ],
              "items": [
                {
                  "day": 3,
                  "name": "虚构课程1",
                  "teacher": "示例教师2",
                  "weekRaw": "1-4,6-8(周)[03-04节]",
                  "room": "示例教室3",
                  "rowHeader": "3、4节\n09:45-11:25"
                },
                {
                  "day": 0,
                  "name": "虚构课程4",
                  "teacher": "示例教师5",
                  "weekRaw": "7-10,12-17(周)[09-10-11节]",
                  "room": "示例教室6",
                  "rowHeader": "9、10、11节\n19:20-21:55"
                },
                {
                  "day": 1,
                  "name": "虚构课程7",
                  "teacher": "示例教师8",
                  "weekRaw": "15-16(周)[05-06-07-08节]",
                  "room": "示例教室9",
                  "rowHeader": "5、6节\n14:30-16:10"
                }
              ],
              "unscheduled": [
                "虚构实践10 示例字段11 1-4周"
              ]
            }
        """.trimIndent()

        val result = QzEduHtmlParser.parseExtractedJson(mockJsOutput, AppRepository.defaultPeriodSlots())

        assertEquals("2036-2037-1", result.detectedSemesterName)
        assertEquals(3, result.availableTerms.size)
        assertEquals(3, result.scheduledCourses.size)

        val landscape = result.scheduledCourses[0]
        assertEquals("虚构课程1", landscape.name)
        assertEquals(3, landscape.startNode)
        assertEquals(2, landscape.step)
        assertTrue(landscape.isActiveInWeek(6))
        assertFalse(landscape.isActiveInWeek(5))

        val planning = result.scheduledCourses[1]
        assertEquals(9, planning.startNode)
        assertEquals(3, planning.step)
        assertEquals("19:20", planning.startTime)
        assertEquals("21:55", planning.endTime)

        val realty = result.scheduledCourses[2]
        assertEquals(5, realty.startNode)
        assertEquals(4, realty.step)
        assertEquals("14:30", realty.startTime)
        assertEquals("18:15", realty.endTime)

        assertEquals(1, result.unscheduledCourses.size)
        assertEquals("虚构实践10", result.unscheduledCourses[0].name)
    }

    @Test
    fun parseRawQzEduHtmlWithHiddenKbcontentAndTermSelector() {
        val sampleHtml = """
            <html>
            <body>
              <select id="xnxq01id" name="xnxq01id">
                <option value="2036-2037-2">2036-2037-2</option>
                <option value="2036-2037-1" selected="selected">2036-2037-1</option>
                <option value="2035-2036-2">2035-2036-2</option>
              </select>
              <table id="kbtable">
                <tr>
                  <th>节次</th>
                  <th>星期一</th>
                  <th>星期二</th>
                  <th>星期三</th>
                  <th>星期四</th>
                  <th>星期五</th>
                  <th>星期六</th>
                  <th>星期日</th>
                </tr>
                <tr>
                  <th>第一大节<br/>07:40-09:20</th>
                  <td>
                    <div id="a-1" class="kbcontent1">虚构课程7</div>
                    <div id="a-2" style="display: none;" class="kbcontent">
                      虚构课程8<br/>
                      <font title="老师">示例教师1</font><br/>
                      <font title="周次(节次)">1-5,7-10(周)[01-02节]</font><br/>
                      <font title="教室">示例教室2</font><br/>
                      ---------------------<br/>
                      虚构课程9<br/>
                      <font title="老师">示例教师3</font><br/>
                      <font title="周次">11-16(周)</font>
                      <font title="节次">[01-02节]</font><br/>
                      <font title="教室">示例教室4</font>
                    </div>
                  </td>
                  <td>&nbsp;</td>
                  <td>&nbsp;</td>
                  <td>
                    <div id="b-2" style="display:none;" class="kbcontent">
                      虚构课程10<br/>
                      <font title="老师">示例教师5</font><br/>
                      <font title="周次(节次)">9-10,12-13(周)[09-10-11节]</font><br/>
                      <font title="教室">示例教室6</font>
                    </div>
                  </td>
                  <td>&nbsp;</td>
                  <td>&nbsp;</td>
                  <td>&nbsp;</td>
                </tr>
                <tr>
                  <td colspan="8">备注：虚构实践11 示例字段12 1-4周; 虚构实践13 示例教师1 5-6周;</td>
                </tr>
              </table>
            </body>
            </html>
        """.trimIndent()

        val result = QzEduHtmlParser.parseRawHtml(sampleHtml, AppRepository.defaultPeriodSlots())

        assertEquals("2036-2037-1", result.detectedSemesterName)
        assertEquals(listOf("2036-2037-2", "2036-2037-1", "2035-2036-2"), result.availableTerms)
        assertEquals(3, result.scheduledCourses.size)

        val c1 = result.scheduledCourses[0]
        assertEquals("虚构课程8", c1.name)
        assertEquals("示例教师1", c1.teacher)
        assertEquals("示例教室2", c1.room)
        assertEquals(0, c1.dayOfWeek)
        assertEquals(1, c1.startNode)
        assertEquals(2, c1.step)
        assertTrue(c1.isActiveInWeek(7))
        assertFalse(c1.isActiveInWeek(6))

        val c2 = result.scheduledCourses[1]
        assertEquals("虚构课程9", c2.name)
        assertEquals("示例教师3", c2.teacher)
        assertEquals(1, c2.startNode)
        assertEquals(2, c2.step)
        assertTrue(c2.isActiveInWeek(12))

        val c3 = result.scheduledCourses[2]
        assertEquals("虚构课程10", c3.name)
        assertEquals(3, c3.dayOfWeek)
        assertEquals(9, c3.startNode)
        assertEquals(3, c3.step)
        assertEquals("19:20", c3.startTime)
        assertEquals("21:55", c3.endTime)

        assertEquals(2, result.unscheduledCourses.size)
    }

    @Test
    fun parseRawQzEduHtmlDetectsUnauthenticatedLoginPage() {
        val loginHtml = """<html><body><form action="/jsxsd/xk/LoginToXk"><input id="userAccount"/></form></body></html>"""
        val result = QzEduHtmlParser.parseRawHtml(loginHtml, AppRepository.defaultPeriodSlots())
        assertTrue(result.scheduledCourses.isEmpty())
        assertTrue(result.diagnosticMessage.contains("登录"))
    }

    @Test
    fun deriveJsxsdTimetableUrlWorksForDirectAndWebVpn() {
        assertEquals(
            "https://jxgl.school-test.invalid/jsxsd/xskb/xskb_list.do",
            QzEduHtmlParser.deriveJsxsdTimetableUrl("https://jxgl.school-test.invalid/jsxsd/framework/xsMainV.htmlx")
        )
        assertEquals(
            "https://webvpn.school-test.invalid/https/synthetic-routee/jsxsd/xskb/xskb_list.do",
            QzEduHtmlParser.deriveJsxsdTimetableUrl("https://webvpn.school-test.invalid/https/synthetic-routee/jsxsd/framework/xsMainV.htmlx")
        )
        assertTrue(QzEduHtmlParser.isPostLoginFrameworkUrl("https://jxgl.school-test.invalid/jsxsd/framework/xsMainV.htmlx"))
        assertFalse(QzEduHtmlParser.isPostLoginFrameworkUrl("https://jxgl.school-test.invalid/jsxsd/xskb/xskb_list.do"))
    }

    @Test
    fun liveAnalyzerDetectsQuestionsAndHighlights() {
        assertEquals(
            LiveFeedType.QUESTION,
            LiveLectureAnalyzer.classifySegment("同学们想一下，为什么三条控制线要先划生态保护红线？")
        )
        assertEquals(
            LiveFeedType.QUESTION,
            LiveLectureAnalyzer.classifySegment("第三排那位同学请回答一下斑块密度怎么算")
        )
        assertEquals(
            LiveFeedType.HIGHLIGHT,
            LiveLectureAnalyzer.classifySegment("这一页非常关键，期末简答题必考这个概念")
        )
        assertEquals(
            LiveFeedType.SPEECH,
            LiveLectureAnalyzer.classifySegment("接下来我们结合海南热带雨林国家公园的案例继续往下看")
        )
        // 过滤仅以“对吧？”结尾的普通陈述口头禅，避免误报刷屏
        assertEquals(
            LiveFeedType.SPEECH,
            LiveLectureAnalyzer.classifySegment("但是蒸汽机发明这样之后呢，我们就进入到了这个工业时代，对吧？")
        )
        // 含疑问词但没有问号的普通课堂陈述句不应误报为提问锚点
        assertEquals(
            LiveFeedType.SPEECH,
            LiveLectureAnalyzer.classifySegment("土地部门分类体系的核心是什么概念呢，就是把农用地统一起来。")
        )
        assertEquals(
            LiveFeedType.SPEECH,
            LiveLectureAnalyzer.classifySegment("这就是为什么 2020 年要出台统一指南。")
        )
        // 讲课自问自答 / 过渡设问必须静默降级为普通讲授，绝不触发悬浮窗与提问弹窗
        assertEquals(
            LiveFeedType.SPEECH,
            LiveLectureAnalyzer.classifySegment("它是怎么运作的呢？")
        )
        assertEquals(
            LiveFeedType.SPEECH,
            LiveLectureAnalyzer.classifySegment("下面我们看看它是什么结构？")
        )
        assertEquals(
            LiveFeedType.SPEECH,
            LiveLectureAnalyzer.classifySegment("那这个指标到底怎么来的呢？")
        )
        assertEquals(
            QuestionConfidence.DIRECT_INTERACTION,
            LiveLectureAnalyzer.classifyQuestionConfidence("哪位同学来说一下这个原因")
        )
        assertEquals(
            QuestionConfidence.MAYBE_QUESTION,
            LiveLectureAnalyzer.classifyQuestionConfidence("为什么耕地保护放在优先位置？")
        )
    }

    @Test
    fun floatingQuestionBannerAutoHidesWhenExpiredOrTeacherResumesSpeaking() {
        val qItem = LiveFeedItem("q1", timeSec = 100, text = "请回答一下占补平衡定义", type = LiveFeedType.QUESTION)
        val s1 = LiveFeedItem("s1", timeSec = 108, text = "我们继续看下一张图。", type = LiveFeedType.SPEECH)
        val s2 = LiveFeedItem("s2", timeSec = 115, text = "耕地保护红线包括三个层面。", type = LiveFeedType.SPEECH)

        // 刚提问 10 秒内且老师尚未连续讲满 2 句：显示
        val activeState = RecordingUiState(elapsedSec = 110, liveFeed = listOf(s1, qItem))
        assertEquals(qItem, FloatingCaptionService.resolveVisibleFloatingQuestion(activeState, null))

        // 用户点 × 关闭：隐藏
        assertEquals(null, FloatingCaptionService.resolveVisibleFloatingQuestion(activeState, "q1"))

        // 老师紧接着继续讲了 2 句以上：自动隐藏不霸屏
        val resumedState = RecordingUiState(elapsedSec = 116, liveFeed = listOf(s2, s1, qItem))
        assertEquals(null, FloatingCaptionService.resolveVisibleFloatingQuestion(resumedState, null))

        // 超过 45 秒未动作：自动超时隐藏
        val expiredState = RecordingUiState(elapsedSec = 150, liveFeed = listOf(qItem))
        assertEquals(null, FloatingCaptionService.resolveVisibleFloatingQuestion(expiredState, null))
    }

    @Test
    fun automaticQuestionsRemainOnlyInTranscript() {
        RecordingSessionManager.beginSession(
            courseId = "c_plan",
            courseName = "国土空间规划原理",
            teacher = "拟例师乙",
            room = "2-226",
            scheduleDesc = "",
            plannedDurationSec = 5400,
            audioPath = "",
            liveEnabled = true,
            liveHint = ""
        )

        // 真实课堂场景还原：00:27 先点名垫话，00:30 补主语，00:34 真正问句，00:40 追问第二句
        RecordingSessionManager.pushLiveChunkResult(
            chunkStartSec = 27,
            paragraphText = "有没有同学可以回答一下上节课?",
            keyAnchors = listOf(ExtractedKeyAnchor(27, "有没有同学可以回答一下上节课?", LiveFeedType.QUESTION))
        )
        RecordingSessionManager.pushLiveChunkResult(
            chunkStartSec = 30,
            paragraphText = "我们讲的国土空间规划原理这本书。",
            keyAnchors = emptyList()
        )
        RecordingSessionManager.pushLiveChunkResult(
            chunkStartSec = 34,
            paragraphText = "是如何给共同的规划来划定章节的？有没有同学可以回答一下？",
            keyAnchors = listOf(ExtractedKeyAnchor(34, "是如何给共同的规划来划定章节的？", LiveFeedType.QUESTION))
        )
        val state = RecordingSessionManager.state.value
        assertTrue(state.liveFeed.none { it.type == LiveFeedType.QUESTION || it.type == LiveFeedType.HIGHLIGHT })
        assertTrue(state.liveFeed.any { it.text.contains("划定章节") })
        assertTrue(state.bookmarks.isEmpty())
    }

    @Test
    fun extractKeyAnchorsSeparatesQuestionsAndHighlightsFromOneMinuteChunk() {
        val segs = listOf(
            TranscriptSegment(2, "在1950年的时候，艾伦·图灵就是计算机之父。"),
            TranscriptSegment(14, "他提出了一个著名问题，机器能不能像人一样思考？后面的科学家都围绕这个问题展开研究。"),
            TranscriptSegment(36, "同学们注意，图灵测试的判定标准是期末简答题必考考点。")
        )
        val anchors = LiveLectureAnalyzer.extractKeyAnchors(segs, chunkStartSec = 420)
        assertEquals(2, anchors.size)
        assertEquals(LiveFeedType.QUESTION, anchors[0].type)
        assertEquals(434, anchors[0].timeSec)
        assertTrue(anchors[0].text.contains("能不能像人一样思考"))
        assertEquals(LiveFeedType.HIGHLIGHT, anchors[1].type)
        assertEquals(456, anchors[1].timeSec)
        assertTrue(anchors[1].text.contains("必考考点"))
    }

    @Test
    fun resolveContextCoursePicksRecentEndedCourseOverInactiveFirstCourse() {
        val cInactive = CourseItem(
            id = "c_land",
            name = "拟例课10",
            teacher = "拟例师丙",
            room = "MOCK-R01",
            dayOfWeek = 0,
            slotId = "1",
            startTime = "07:40",
            endTime = "09:20",
            activeWeeks = setOf(5)
        )
        val cRecent = CourseItem(
            id = "c_policy",
            name = "形势与政策7",
            teacher = "文金顺",
            room = "(观澜湖)3-B203",
            dayOfWeek = 4, // 周五
            slotId = "5",
            startTime = "14:30",
            endTime = "16:10",
            activeWeeks = setOf(13)
        )
        val cTonight = CourseItem(
            id = "c_rs",
            name = "拟例课12",
            teacher = "谷秀兰",
            room = "(观澜湖)2-224",
            dayOfWeek = 4, // 周五
            slotId = "9",
            startTime = "19:20",
            endTime = "21:55",
            activeWeeks = setOf(13)
        )

        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 27, 16, 25, 0) // 周五 16:25（刚下《形势与政策7》）
        }
        val picked = ClassAlarmScheduler.resolveContextCourse(
            courses = listOf(cInactive, cRecent, cTonight),
            currentWeek = 13,
            leadMinutes = 3,
            nowMillis = cal.timeInMillis
        )
        assertEquals("形势与政策7", picked?.name)
    }

    @Test
    fun parseRawQzEduHtmlDetectsCasAndWebVpnLoginPages() {
        val casHtml = """<html><body><form id="casLoginForm" action="/authserver/login"><input type="password"/></form></body></html>"""
        val casRes = QzEduHtmlParser.parseRawHtml(casHtml, AppRepository.defaultPeriodSlots())
        assertTrue(casRes.scheduledCourses.isEmpty())
        assertTrue(casRes.diagnosticMessage.contains("登录"))

        assertTrue(
            QzEduHtmlParser.isLoginOrAuthPage(
                "<html><body>请登录</body></html>",
                "https://webvpn.school-test.invalid/login"
            )
        )
    }

    @Test
    fun parseRawQzEduHtmlKeepsSameDayDifferentNodeCoursesWithoutSectionTag() {
        val html = """
            <html><body>
              <table>
                <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th><th>星期四</th><th>星期五</th></tr>
                <tr>
                  <th>1-2节<br/>07:40-09:20</th>
                  <td><div class="kbcontent">虚构课程3<br/><font title="老师">示例教师1</font><br/><font title="周次">1-16(周)</font><br/><font title="教室">示例教室2</font></div></td>
                  <td></td><td></td><td></td><td></td>
                </tr>
                <tr>
                  <th>5-6节<br/>14:30-16:10</th>
                  <td><div class="kbcontent">虚构课程3<br/><font title="老师">示例教师1</font><br/><font title="周次">1-16(周)</font><br/><font title="教室">示例教室2</font></div></td>
                  <td></td><td></td><td></td><td></td>
                </tr>
                <tr>
                  <td colspan="6">备注：虚构实践4 示例字段5 1-2周；虚构实践6 示例字段7 3-4周；</td>
                </tr>
              </table>
            </body></html>
        """.trimIndent()
        val res = QzEduHtmlParser.parseRawHtml(html, AppRepository.defaultPeriodSlots())
        assertEquals(2, res.scheduledCourses.size)
        assertEquals(listOf(1, 5), res.scheduledCourses.map { it.startNode }.sorted())
        assertEquals(2, res.unscheduledCourses.size)
    }

    @Test
    fun b4JsoupParserHandlesNestedDivsAndRowspan() {
        val html = """
            <html><body>
              <table>
                <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th><th>星期四</th><th>星期五</th></tr>
                <tr>
                  <th rowspan="2">上午<br/>1-2节</th>
                  <td rowspan="2">
                    <div class="kbcontent">
                      <div><span>虚构课程5</span></div>
                      <font title="老师">示例教师1</font><br/>
                      <font title="周次(节次)">1-16(周)[01-02节]</font><br/>
                      <font title="教室">示例教室2</font>
                    </div>
                  </td>
                  <td></td><td></td><td></td><td></td>
                </tr>
                <tr>
                  <td>
                    <div class="kbcontent">
                      虚构课程6<br/>
                      <font title="老师">示例教师3</font><br/>
                      <font title="周次(节次)">1-16(周)[03-04节]</font><br/>
                      <font title="教室">示例教室4</font>
                    </div>
                  </td>
                  <td></td><td></td><td></td>
                </tr>
              </table>
            </body></html>
        """.trimIndent()
        val res = QzEduHtmlParser.parseRawHtml(html, AppRepository.defaultPeriodSlots())
        val econ = res.scheduledCourses.find { it.name == "虚构课程5" }
        val land = res.scheduledCourses.find { it.name == "虚构课程6" }
        assertTrue(econ != null && econ.dayOfWeek == 0)
        // 第二行第1列被 rowspan 占用，td 首个元素应顺延映射至 星期二(dayOfWeek=1)
        assertTrue(land != null && land.dayOfWeek == 1)
    }

    @Test
    fun educationImportRequiresAnExplicitMatchingSecureOrigin() {
        val source = "https://portal.example.invalid/jsxsd/index"
        val target = "https://portal.example.invalid/jsxsd/xskb/xskb_list.do"
        assertEquals(target, EduTlsTrustManager.checkedTimetableTarget(source, target).toString())
        assertTrue(runCatching { EduTlsTrustManager.checkedTimetableTarget(null, target) }.isFailure)
        assertTrue(runCatching { EduTlsTrustManager.checkedTimetableTarget(source, "http://portal.example.invalid/page") }.isFailure)
        assertTrue(runCatching { EduTlsTrustManager.checkedTimetableTarget(source, "https://sso.portal.example.invalid/page") }.isFailure)
        assertTrue(runCatching { EduTlsTrustManager.checkedTimetableTarget(source, "https://portal.example.invalid:9443/page") }.isFailure)
        assertEquals(null, QzEduHtmlParser.deriveJsxsdTimetableUrl("http://portal.example.invalid/jsxsd/index"))
    }
}
