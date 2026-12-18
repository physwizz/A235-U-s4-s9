// Install page: "at your own risk" box + "go back to stock" guide (English + Arabic).
// Uses the site's own data-only="en|ar" switch, so it follows the language button with no extra wiring.
(function(){
  const host=document.querySelector('#install .ig')||document.querySelector('#install .wrap')||document.querySelector('#install');
  if(!host||host.querySelector('.zrisk'))return;
  const bi=(en,ar,tag)=>`<${tag||'span'} data-only="en">${en}</${tag||'span'}><${tag||'span'} data-only="ar" lang="ar" dir="rtl">${ar}</${tag||'span'}>`;

  // 1. risk box (top of the page)
  const risk=document.createElement('aside');
  risk.className='zrisk';risk.setAttribute('role','note');risk.id='risk';
  risk.innerHTML=
    `<h2><span aria-hidden="true">⚠️</span>${bi('Do this at your own risk','افعل ذلك على مسؤوليتك الخاصة')}</h2>`+
    bi('Flashing a custom ROM is done entirely at your own risk. Project Zest is an independent community project, not made or supported by Samsung. Nobody on the team is responsible for anything that happens to your phone or your data.',
       'تثبيت روم مخصص يتم بالكامل على مسؤوليتك الخاصة. Project Zest مشروع مجتمعي مستقل وليس من Samsung ولا تدعمه. لا يتحمل فريق المشروع أي مسؤولية عمّا يحدث لهاتفك أو بياناتك.','p')+
    `<ul data-only="en"><li>Your data can be wiped. Back up everything first.</li><li>A bad flash can leave the phone not booting (a "brick").</li><li>Unlocking the bootloader / flashing trips Knox permanently and can void your warranty.</li><li>Some apps (banking, Samsung Pay, Secure Folder) may stop working.</li></ul>`+
    `<ul data-only="ar" lang="ar" dir="rtl"><li>قد تُمسح بياناتك. خذ نسخة احتياطية من كل شيء أولًا.</li><li>التثبيت الخاطئ قد يجعل الهاتف لا يعمل (brick).</li><li>فتح البوتلودر أو التثبيت يفعّل Knox بشكل دائم وقد يلغي الضمان.</li><li>قد تتوقف بعض التطبيقات (البنوك، Samsung Pay، المجلد الآمن).</li></ul>`;
  host.prepend(risk);

  // 2. back to stock (after the steps, before the FAQ)
  const s=document.createElement('section');
  s.className='zstock';s.id='stock';
  s.innerHTML=
    `<h2>${bi('How to go back to stock','كيف ترجع إلى النظام الأصلي')}</h2>`+
    bi('This wipes your phone. Back up first.','هذا سيمسح هاتفك. خذ نسخة احتياطية أولًا.','p')+
    `<ol>`+
    `<li><div>${bi('Download the official stock firmware for your exact model and region (CSC), for example with Samloader, Frija or SamMobile. The model number is on Settings → About phone.','نزّل الفيرموير الرسمي لموديلك ومنطقتك (CSC) بالضبط، مثلًا عبر Samloader أو Frija أو SamMobile. رقم الموديل في الإعدادات ← حول الهاتف.','p')}</div></li>`+
    `<li><div>${bi('On a Windows PC, install the Samsung USB driver and open Odin.','على كمبيوتر ويندوز، ثبّت تعريف Samsung USB وافتح برنامج Odin.','p')}</div></li>`+
    `<li><div>${bi('Power the phone off, then boot into Download Mode (usually Volume Up + Volume Down while plugging in the USB cable) and confirm.','أطفئ الهاتف ثم ادخل وضع التنزيل Download Mode (غالبًا بالضغط على رفع وخفض الصوت معًا أثناء توصيل كابل USB) ثم أكّد.','p')}</div></li>`+
    `<li><div>${bi('In Odin, load the files into BL, AP, CP and CSC. Choose CSC (not HOME_CSC) for a clean install.','في Odin، حمّل الملفات في BL وAP وCP وCSC. اختر CSC (وليس HOME_CSC) للتثبيت النظيف.','p')}</div></li>`+
    `<li><div>${bi('Press Start and wait for PASS. Do not unplug the cable. The phone reboots into stock One UI.','اضغط Start وانتظر حتى تظهر PASS. لا تفصل الكابل. سيعيد الهاتف التشغيل إلى One UI الأصلي.','p')}</div></li>`+
    `</ol>`+
    bi('Note: Knox stays tripped after going back to stock. Samsung does not allow it to be reset.','ملاحظة: يبقى Knox مفعّلًا حتى بعد الرجوع للنظام الأصلي، ولا تسمح Samsung بإعادته.','p').replaceAll('<p ','<p class="muted note" ');
  const faq=host.querySelector('.ig-faq'),anchor=faq&&(faq.previousElementSibling&&faq.previousElementSibling.classList.contains('ig-head')?faq.previousElementSibling:faq);
  if(anchor)anchor.before(s);else host.append(s);
})();
