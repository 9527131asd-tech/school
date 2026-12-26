const {date,fail}=require('../../ui')
const app=getApp()
Page({
  data:{user:null,mode:'recommended',rows:[],username:'',password:'',invite:'',tags:'',signup:false},
  async onShow(){
    if(!wx.getStorageSync('token')) return this.setData({user:null,rows:[]})
    try {
      const user=await app.request('/me')
      this.setData({user,tags:user.tags});await this.load()
    } catch(e){ if(!wx.getStorageSync('token')) this.setData({user:null});fail(e) }
  },
  input(e){this.setData({[e.currentTarget.dataset.key]:e.detail.value})},
  toggle(){this.setData({signup:!this.data.signup})},
  async auth(){
    const {username,password,invite,signup}=this.data
    try {
      const r=await app.request(signup?'/register':'/login','POST',{username,password,invite})
      wx.setStorageSync('token',r.token);this.setData({password:'',invite:'',mode:'recommended',signup:false});await this.onShow()
    } catch(e){fail(e)}
  },
  async logout(){
    try {await app.request('/logout','POST')} catch(e){if(wx.getStorageSync('token')) return fail(e)}
    wx.removeStorageSync('token');this.setData({user:null,rows:[]})
  },
  async save(){try{await app.request('/me/interests','PUT',{tags:this.data.tags});await this.load();wx.showToast({title:'兴趣已保存'})}catch(e){fail(e)}},
  async load(){
    const mode=this.data.mode
    const list=await app.request('/events?mode='+mode)
    if(mode===this.data.mode) this.setData({rows:list.map(x=>({...x,when:date(x.starts)}))})
  },
  async tab(e){this.setData({mode:e.currentTarget.dataset.mode,rows:[]});try{await this.load()}catch(err){fail(err)}},
  open(e){wx.navigateTo({url:'/pages/event/event?id='+e.currentTarget.dataset.id})},
  create(){wx.navigateTo({url:'/pages/manage/manage'})}
})
