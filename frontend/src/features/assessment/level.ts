export const axes = ['听力理解', '阅读理解', '写作表达', '翻译转换', '词汇语法', '逻辑思辨'] as const
export const goals = [
  {
    code: 'CET4', name: '大学英语四级', topic: '校园通知与日常表达',
    target: [70, 72, 64, 65, 70, 60], weights: [25, 25, 15, 15, 12, 8],
  },
  {
    code: 'CET6', name: '大学英语六级', topic: '讲座、长阅读与观点对照',
    target: [78, 82, 74, 76, 80, 72], weights: [24, 26, 15, 15, 10, 10],
  },
  {
    code: 'POSTGRAD', name: '考研英语', topic: '长难句、论证与英译中',
    target: [45, 85, 78, 80, 82, 82], weights: [0, 32, 23, 15, 13, 17],
  },
  {
    code: 'IELTS_ACADEMIC', name: '雅思', topic: '学术类 · 图表与观点论证',
    target: [82, 80, 82, 58, 78, 80], weights: [27, 25, 25, 3, 8, 12],
  },
  {
    code: 'TOEFL_IBT', name: '托福', topic: 'iBT · 校园与学术讨论',
    target: [85, 82, 80, 55, 80, 78], weights: [30, 25, 22, 3, 10, 10],
  },
  {
    code: 'COMMUNICATION', name: '英语熟练交流', topic: '日常听懂与书面回应',
    target: [85, 65, 62, 65, 72, 65], weights: [38, 12, 12, 13, 15, 10],
  },
]

export const lessons = [
  '精听短对话，听写时间、地点和转折信息',
  '读一篇短文，标出主旨句和同义改写',
  '写一段英文回复，检查观点、理由和衔接',
  '双向翻译短句，检查否定和时间信息',
  '用语境填空复习词形和常用搭配',
  '从短文中找出论点、证据和隐含假设',
]

export interface Question {
  axis: number
  prompt: string
  text?: string
  audio?: string
  choices: string[]
  // 单选记录一个索引，拼句按顺序记录词块索引。
  answer: number[]
}

const reading = 'The library café is closed for repairs until Friday. The reading room remains open, but students must use the east entrance.'
const study = 'Students who visited the library more often also scored higher. The study involved 60 volunteers from one school and did not track their study hours.'

export const questions: Question[] = [
  { axis: 4, prompt: '看图填空', text: '🚲  She goes to class by ___.', choices: ['foot', 'bike', 'walk', 'riding'], answer: [1] },
  { axis: 4, prompt: '选择合适的介词', text: 'The train leaves ___ 8:30 a.m.', choices: ['in', 'on', 'at', 'for'], answer: [2] },
  { axis: 4, prompt: '选择正确的词形', text: 'We look forward to ___ you.', choices: ['seeing', 'see', 'saw', 'seen'], answer: [0] },
  { axis: 4, prompt: '补全句子', text: 'If I had known, I ___ you.', choices: ['will call', 'call', 'would have called', 'am calling'], answer: [2] },
  { axis: 4, prompt: '选择合适的搭配', text: 'The team must ___ a decision today.', choices: ['do', 'make', 'put', 'set'], answer: [1] },

  { axis: 0, prompt: '活动最终安排在哪天？', audio: 'We planned to meet on Friday, but the event has been moved to Monday.', choices: ['Friday', 'Wednesday', 'Monday'], answer: [2] },
  { axis: 0, prompt: '说话人建议怎么去车站？', audio: 'The buses are full and taxis cost too much. Why don’t we walk to the station?', choices: ['步行', '乘公交车', '打车'], answer: [0] },
  { axis: 0, prompt: '选出听到的数字', audio: 'The last train for London leaves from platform thirteen.', text: 'Platform ___', choices: ['30', '13', '3'], answer: [1] },
  { axis: 0, prompt: '说话人为什么打电话？', audio: 'I ordered a blue coat, but a green one arrived. Could you send me the right color?', choices: ['询价', '退掉订单', '申请换货'], answer: [2] },
  { axis: 0, prompt: '通知主要讲了什么？', audio: 'During exam week the library will stay open until midnight, two hours later than usual.', choices: ['延长开放时间', '考试推迟', '图书馆暂停开放'], answer: [0] },

  { axis: 1, prompt: 'Which service is still available?', text: reading, choices: ['Buying coffee', 'Using the reading room', 'Ordering lunch'], answer: [1] },
  { axis: 1, prompt: 'Where should students enter?', text: reading, choices: ['Through the café', 'At the west gate', 'On the east side'], answer: [2] },
  { axis: 1, prompt: 'Why is the café closed?', text: reading, choices: ['Maintenance work', 'Staff training', 'A holiday'], answer: [0] },
  { axis: 1, prompt: 'What did the researchers observe?', text: study, choices: ['Fewer visits meant better scores', 'Higher scores among frequent visitors', 'No relationship'], answer: [1] },
  { axis: 1, prompt: 'Which information was missing?', text: study, choices: ['Number of volunteers', 'Number of schools', 'Time spent studying'], answer: [2] },
  { axis: 5, prompt: '哪项结论有证据支持？', text: study, choices: ['到馆频率与成绩相关', '去图书馆一定能提分', '学习时间不影响成绩'], answer: [0] },
  { axis: 5, prompt: '哪种做法有助于检验学习时间的影响？', text: study, choices: ['只看最高分', '比较学习时长相近的学生', '去掉所有低分'], answer: [1] },
  { axis: 5, prompt: '为什么不能直接推广至全国学生？', text: study, choices: ['研究没有记录成绩', '没有学生去图书馆', '样本来自同一所学校'], answer: [2] },

  { axis: 3, prompt: '看中文，用英文词块拼句', text: '图书馆周日闭馆。', choices: ['on', 'closes', 'The library', 'Sundays.', 'at'], answer: [2, 1, 0, 3] },
  { axis: 3, prompt: '看英文，用中文词块拼句', text: 'The train does not stop here.', choices: ['停靠', '这趟列车', '在这里', '不会', '已经'], answer: [1, 3, 2, 0] },
  { axis: 3, prompt: '看中文，用英文词块拼句', text: '我从未去过伦敦。', choices: ['been to', 'London.', 'I have', 'never', 'ever'], answer: [2, 3, 0, 1] },
  { axis: 3, prompt: '看英文，用中文词块拼句', text: 'She missed the bus because she got up late.', choices: ['起晚了，', '错过了', '因为她', '公交车。', '所以'], answer: [2, 0, 4, 1, 3] },
  { axis: 3, prompt: '看中文，用英文词块拼句', text: '尽管下着雨，我们还是继续比赛。', choices: ['the game.', 'it was raining,', 'we continued', 'Although', 'but'], answer: [3, 1, 2, 0] },

  { axis: 5, prompt: '为观点选择最有力的论据', text: 'The library should stay open later.', choices: ['Many students finish class after closing time.', 'The library is painted blue.', 'Books are made of paper.'], answer: [0] },
  { axis: 5, prompt: '哪句话与下列说法矛盾？', text: 'Every student submitted the essay on time.', choices: ['Jo submitted it early.', 'Lee submitted it late.', 'Sam submitted it on time.'], answer: [1] },
  { axis: 2, prompt: '用词块将主动句改写成被动句', text: 'The team finished the project yesterday.', choices: ['was finished', 'yesterday.', 'The project', 'by the team', 'has finished'], answer: [2, 0, 3, 1] },
  { axis: 2, prompt: '组织邮件，按问候、说明原因、提出改期、落款的顺序拼写', text: '你周五有考试，想把小组会议改到周一。', choices: ['Could we meet on Monday instead?', 'Best, Lin', 'Hi Sam,', 'I have an exam on Friday.', 'I am free on Friday.'], answer: [2, 3, 0, 1] },
]

export function score(question: Question, selected: number[]) {
  return Number(question.answer.length === selected.length &&
    question.answer.every((id, i) => id === selected[i]))
}

// null 表示尚未作答或无法播放，不能视作答错。
export function report(goal: typeof goals[number], results: (number | null)[]) {
  const scores = axes.map((_, axis) => {
    const group = questions.flatMap((q, i) => q.axis === axis ? [results[i]] : [])
    if (group.some(value => value == null)) return null
    return Math.round(10000 * group.reduce<number>((sum, value) => sum + (value ?? 0), 0) / group.length)
  })
  const priorities = goal.weights.map((weight, axis) => ({
    axis, gap: weight * Math.max(0, 1 - (scores[axis] ?? 0) / (goal.target[axis] * 100)),
  })).filter(item => goal.weights[item.axis] > 0)
  const coverage = priorities.some(item => scores[item.axis] === null) ? null :
    Math.round(100 - priorities.reduce((sum, item) => sum + item.gap, 0))
  const ranked = priorities.filter(item => scores[item.axis] !== null)
    .sort((a, b) => b.gap - a.gap || goal.weights[b.axis] - goal.weights[a.axis])
  const plan = [12, 8, 5].map((minutes, i) => ({ minutes, axis: ranked[i].axis }))
  return { scores, coverage, plan }
}
