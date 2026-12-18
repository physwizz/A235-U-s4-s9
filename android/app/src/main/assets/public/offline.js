// offline page: text in the language the visitor picked (boot.js already set <html lang>), plus the newest ROM version
// this phone saw while it was online (saved by roms.js)
(function(){
  // [kicker, title, text, home button, "last version seen: "]
  const T={
    en:['OFFLINE','You are offline','This page is not saved on your phone yet. Connect to the internet and try again.','Home','Last version seen: '],
    ar:['بدون إنترنت','مفيش إنترنت دلوقتي','الصفحة دي لسه مش محفوظة على جهازك. اتصل بالنت وجرّب تاني.','الرئيسية','آخر إصدار شفناه: '],
    fa:['آفلاین','شما آفلاین هستید','این صفحه هنوز روی دستگاه شما ذخیره نشده است. به اینترنت وصل شوید و دوباره تلاش کنید.','خانه','آخرین نسخهٔ دیده‌شده: '],
    id:['OFFLINE','Anda sedang offline','Halaman ini belum tersimpan di ponsel Anda. Sambungkan ke internet lalu coba lagi.','Beranda','Versi terakhir yang terlihat: '],
    de:['OFFLINE','Du bist offline','Diese Seite ist noch nicht auf deinem Gerät gespeichert. Verbinde dich mit dem Internet und versuche es erneut.','Startseite','Zuletzt gesehene Version: '],
    es:['SIN CONEXIÓN','Estás sin conexión','Esta página aún no está guardada en tu teléfono. Conéctate a internet e inténtalo de nuevo.','Inicio','Última versión vista: '],
    pt:['OFFLINE','Você está offline','Esta página ainda não foi salva no seu telefone. Conecte-se à internet e tente novamente.','Início','Última versão vista: '],
    hi:['ऑफ़लाइन','आप ऑफ़लाइन हैं','यह पेज अभी आपके फ़ोन में सेव नहीं है। इंटरनेट से जुड़ें और फिर कोशिश करें।','होम','आखिरी देखा गया वर्ज़न: '],
    vi:['NGOẠI TUYẾN','Bạn đang ngoại tuyến','Trang này chưa được lưu trên điện thoại. Hãy kết nối internet và thử lại.','Trang chủ','Phiên bản đã thấy gần nhất: ']
  };
  const l=document.documentElement.lang,t=T[l]||T.en,set=(id,v)=>{const e=document.getElementById(id);if(e)e.textContent=v};
  set('o-k',t[0]);set('o-h',t[1]);set('o-p',t[2]);set('o-a',t[3]);
  document.title=t[1]+' — Project Zest';
  // the connection is back: try the page again by itself.
  // Registered BEFORE the optional "last version" block below: that block returns early when no version was saved,
  // and the page used to stay stuck on "offline" after the connection came back (tests/offline.test.mjs)
  addEventListener('online',()=>location.reload());
  try{
    const v=JSON.parse(localStorage.getItem('zlast')||'null'),p=document.getElementById('last');
    if(!v||!v.name||!p)return;
    p.textContent=t[4]+v.name+(v.info?' — '+v.info:'');
    p.hidden=false;
  }catch(e){}
})();
