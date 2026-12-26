function fail(e) { wx.showModal({title:'操作提示',content:e.message || e.errMsg || '操作失败',showCancel:false}) }
function date(seconds) {
  const d = new Date(seconds * 1000)
  const pad = n => String(n).padStart(2,'0')
  return d.getFullYear()+'-'+pad(d.getMonth()+1)+'-'+pad(d.getDate())+' '+pad(d.getHours())+':'+pad(d.getMinutes())
}
module.exports={fail,date}
