const {date,fail}=require('../../ui')
const app=getApp()
function stamp(text){
  const m=/^(\d{4})-(\d\d)-(\d\d) (\d\d):(\d\d)$/.exec(text)
  if(!m) throw new Error('时间格式应为 YYYY-MM-DD HH:mm')
  const dt=new Date(+m[1],+m[2]-1,+m[3],+m[4],+m[5])
  if(date(dt.getTime()/1000)!==text)throw new Error('日期或时间无效')
  return dt.getTime()/1000
}
Page({
  data:{form:{title:'',details:'',venue:'',lat:null,lng:null,tags:'',radius:100,capacity:30}},
  onLoad(){
    const t=Date.now()/1000
    this.setData({'form.closes':date(t+3600),'form.starts':date(t+7200),'form.opens':date(t+5400),'form.ends':date(t+10800)})
  },
  input(e){this.setData({['form.'+e.currentTarget.dataset.key]:e.detail.value})},
  location(){wx.chooseLocation({success:r=>this.setData({'form.lat':r.latitude,'form.lng':r.longitude,'form.venue':r.name||r.address}),fail:()=>fail(new Error('未选定场地，可重新选择。'))})},
  async submit(){
    try{
      const f={...this.data.form}
      if(!f.title.trim()||!f.venue||f.lat===null)throw new Error('请填写活动名称并选择场地')
      for(const k of ['closes','starts','opens','ends'])f[k]=stamp(f[k])
      for(const k of ['radius','capacity'])f[k]=Number(f[k])
      await app.request('/events','POST',f);wx.navigateBack()
    }catch(e){fail(e)}
  }
})
