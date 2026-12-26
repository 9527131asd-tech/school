const {date,fail}=require('../../ui')
const app=getApp()
Page({
  data:{info:null,roster:null},
  onLoad(options){this.id=options.id;this.reload().catch(fail)},
  async reload(){
    const info=await app.request('/events/'+this.id), e=info.event
    this.setData({info,starts:date(e.starts),opens:date(e.opens),ends:date(e.ends),closes:date(e.closes)})
    if(info.owned){
      const roster=await app.request('/events/'+this.id+'/roster')
      this.setData({roster:roster.map(r=>({...r,status:r.checked?'已签到 '+date(r.checked):'未签到'}))})
    }
  },
  async change(e){
    const op=e.currentTarget.dataset.op
    try{
      if(op==='withdraw'){
        const yes=await new Promise(resolve=>wx.showModal({title:'下架本场活动？',content:'下架后报名和签到将关闭。',success:r=>resolve(r.confirm),fail:()=>resolve(false)}))
        if(!yes)return
      }
      await app.request('/events/'+this.id+'/'+(op==='withdraw'?'withdraw':'register'),op==='cancel'?'DELETE':'POST')
      await this.reload()
    }catch(err){fail(err)}
  },
  async check(){
    try{
      const pos=await new Promise((resolve,reject)=>wx.getLocation({type:'gcj02',success:resolve,fail:()=>reject(new Error('未取得位置。请检查微信定位权限后重试。'))}))
      await app.request('/events/'+this.id+'/checkin','POST',{lat:pos.latitude,lng:pos.longitude})
      await this.reload();wx.showToast({title:'签到成功'})
    }catch(e){fail(e)}
  }
})
