App({
  base: 'http://127.0.0.1:8080/api',
  request(path, method = 'GET', data) {
    return new Promise((resolve,reject) => wx.request({
      url: this.base + path, method, data,
      header: {Authorization: 'Bearer ' + (wx.getStorageSync('token') || '')},
      success: res => {
        if (res.statusCode >= 200 && res.statusCode < 300) return resolve(res.data)
        if (res.statusCode === 401) wx.removeStorageSync('token')
        reject(new Error(res.data.message || '请求失败，请检查输入'))
      },
      fail: () => reject(new Error('连接失败，请检查服务地址和网络'))
    }))
  }
})
