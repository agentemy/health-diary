'use strict';
const $ = id => document.getElementById(id);
const csrf = document.querySelector('meta[name=csrf]').content;
const metrics = {PULSE:'Пульс, уд/мин',SYS:'Верхнее давление, мм рт. ст.',DIA:'Нижнее давление, мм рт. ст.',GLUCOSE:'Глюкоза, ммоль/л'};
const catalog = {'Яблоко':[52,0.3,0.2,13.8],'Гречка варёная':[110,4.2,1.1,21.3],'Овсяные хлопья':[370,13,7,62],'Йогурт натуральный':[61,3.5,3.3,4.7]};
const fmt = n => Number(n).toLocaleString('ru-RU',{maximumFractionDigits:1});
const showTime = s => s.replace('T',' ').slice(0,16);
const facts = a => fmt(a[0])+' ккал · Б '+fmt(a[1])+' г · Ж '+fmt(a[2])+' г · У '+fmt(a[3])+' г';
const total = rows => rows.reduce((a,r)=>a.map((v,i)=>v+r.data.totals[i]),[0,0,0,0]);
const outside = d => (d.low!=null && d.value<d.low) || (d.high!=null && d.value>d.high);
function node(tag,text){const el=document.createElement(tag);el.textContent=text;return el;}
function today(d=new Date()){return new Date(d.getTime()-d.getTimezoneOffset()*60000).toISOString().slice(0,16);}
function formatDate(value){
    const [date,clock]=value.split('T');
    return date.split('-').reverse().join('.')+(clock?' '+clock.slice(0,5):'');
}
function parseDateField(field){
    const match=/^(\d{2})\.(\d{2})\.(\d{4})(?: (\d{2}):(\d{2}))?$/.exec(field.value);
    if(!match || Boolean(match[4])!==(field.dataset.date==='datetime'))return null;
    const [,d,m,y,h,min]=match,iso=y+'-'+m+'-'+d;
    const parsed=new Date(iso+'T12:00Z');
    if(!Number.isFinite(parsed.valueOf()) || parsed.toISOString().slice(0,10)!==iso || Number(h)>23 || Number(min)>59)return null;
    return iso+(h?'T'+h+':'+min:'');
}
for(const field of document.querySelectorAll('[data-date]')){
    field.oninput=()=>field.setCustomValidity(parseDateField(field)?'':'Введите дату в формате '+field.placeholder);
    field.form.addEventListener('formdata',e=>e.formData.set(field.name,parseDateField(field)||''));
}
function defaults(form){
    if(form.id==='mealForm')form.elements.clock.value=today().slice(11);
    for(const input of form.querySelectorAll('[data-date]')){
        input.value=formatDate(input.dataset.date==='date'?today().slice(0,10):today()); input.setCustomValidity('');
    }
}
async function request(path,method='GET',body){
    const headers={'X-CSRF-TOKEN':csrf};
    if(body && !(body instanceof FormData)){headers['Content-Type']='application/json';body=JSON.stringify(body);}
    const res=await fetch('/api/'+path,{method,headers,body});
    if(res.status===401 || res.redirected){location.reload();throw Error('Требуется вход');}
    if(!res.ok && path.startsWith('providers/')){
        const messages={429:'Слишком много запросов. Повторите через минуту.',422:'Не удалось определить состав. Уточните блюдо и массу.',503:'GigaChat недоступен. Проверьте настройку GIGACHAT_AUTH_KEY на сервере.'};
        throw Error(messages[res.status] || 'Сервис не ответил. Проверьте подключение и настройки API или заполните данные вручную.');
    }
    if(!res.ok) throw Error('Запрос отклонён ('+res.status+'). Проверь поля, диапазон и размер файла.');
    return res.headers.get('content-type')?.includes('application/json') ? res.json() : null;
}
function handle(task){return async event=>{try{await task(event);}catch(error){$('status').textContent=error.message;}};}
function card(container,title,detail){
    const box=document.createElement('article');
    box.append(node('strong',title),node('p',detail));container.append(box);return box;
}
function action(box,text,task){
    const button=node('button',text);button.type='button';button.onclick=handle(task);box.append(button);
}
function edit(form,id,values){
    form.dataset.id=id;
    for(const [key,value] of Object.entries(values)){
        const field=form.elements.namedItem(key);
        if(field && field.type!=='file'){field.value=field.dataset.date?formatDate(value):value??'';field.setCustomValidity('');}
    }
    if(form.id==='mealForm')preview();form.scrollIntoView({block:'center'});form.querySelector('input').focus();
}
function clearForm(form){form.reset();delete form.dataset.id;defaults(form);if(form.id==='mealForm')preview();}
function controls(box,path,row,form,values){
    if(form)action(box,'Изменить',()=>edit(form,row.id,values));
    action(box,'Удалить',async()=>{
        if(!confirm('Удалить запись?'))return;
        await request(path+'/'+row.id,'DELETE');
        if(form?.dataset.id===row.id)clearForm(form);
        await refresh();
    });
}
let readings=[], chart, reportCharts=[];
function draw(canvas,items,metric){
    const data=items.map(r=>r.data).filter(d=>d.metric===metric).sort((a,b)=>a.time.localeCompare(b.time));
    return new Chart(canvas,{type:'line',data:{datasets:[{label:metrics[metric],data:data.map(d=>({x:new Date(d.time).getTime(),y:d.value})),
        borderColor:'#16705a',pointRadius:5,pointBackgroundColor:data.map(d=>outside(d)?'#b34126':'#16705a')}]},
        options:{animation:false,maintainAspectRatio:false,scales:{x:{type:'linear',ticks:{maxTicksLimit:5,callback:n=>new Date(n).toLocaleString('ru-RU',{day:'2-digit',month:'2-digit',hour:'2-digit',minute:'2-digit'})}}},
        plugins:{tooltip:{callbacks:{title:items=>showTime(data[items[0].dataIndex].time)}}}}});
}
function redraw(){chart?.destroy();chart=draw($('chart'),readings,$('series').value);}
function empty(container){if(!container.children.length)container.append(node('p','Записей пока нет.'));}
let seenNotices;
let reminderAudio;
const pendingNotices=[];
const reminderDialog=$('reminderDialog');
const notificationChannel=$('notificationChannel');
const notificationAddress=$('notificationAddress');
const saveNotificationSettings=$('saveNotificationSettings');
const notificationChannelStatus=$('notificationChannelStatus');
let smtpConfigured=false;

function updateNotificationSettings(){
    const emailSelected=notificationChannel.value==='EMAIL';
    $('notificationAddressField').hidden=!emailSelected;
    notificationAddress.required=emailSelected;
    notificationChannelStatus.textContent=emailSelected&&!smtpConfigured
        ?'SMTP на сервере не настроен. Пока напоминания будут появляться на сайте.':'';
}

function showNotificationChannel(preference){
    smtpConfigured=preference.smtpConfigured;
    notificationChannel.value=preference.channel;
    notificationAddress.value=preference.address;
    notificationChannel.disabled=false;
    notificationAddress.disabled=false;
    saveNotificationSettings.disabled=false;
    updateNotificationSettings();
}

notificationChannel.onchange=updateNotificationSettings;
$('notificationSettings').onsubmit=async event=>{
    event.preventDefault();
    notificationChannel.disabled=true;
    notificationAddress.disabled=true;
    saveNotificationSettings.disabled=true;
    try{
        const preference=await request('reminders/channel','PUT',{
            channel:notificationChannel.value,address:notificationAddress.value.trim()
        });
        showNotificationChannel(preference);
        notificationChannelStatus.textContent='Настройки сохранены. '+notificationChannelStatus.textContent;
    }catch(error){
        notificationChannel.disabled=false;
        notificationAddress.disabled=false;
        saveNotificationSettings.disabled=false;
        notificationChannelStatus.textContent=error.message;
    }
};

function playReminderSound(){
    if(reminderAudio?.state!=='running')return;
    const tone=reminderAudio.createOscillator();
    const volume=reminderAudio.createGain();
    const now=reminderAudio.currentTime;
    tone.frequency.value=660;
    volume.gain.setValueAtTime(0.15,now);
    volume.gain.exponentialRampToValueAtTime(0.001,now+0.5);
    tone.connect(volume).connect(reminderAudio.destination);
    tone.start(now);
    tone.stop(now+0.5);
}

$('reminderSound').addEventListener('click',handle(async()=>{
    reminderAudio ??= new AudioContext();
    await reminderAudio.resume();
    playReminderSound();
    $('reminderSound').textContent='Звук включён';
    $('reminderSound').disabled=true;
}));

function showNextNotice(){
    if(reminderDialog.open || !pendingNotices.length)return;
    const notice=pendingNotices.shift();
    $('reminderMessage').textContent=notice.medicine+' · '+showTime(notice.time);
    reminderDialog.showModal();
    playReminderSound();
}

reminderDialog.addEventListener('close',showNextNotice);

async function notices(){
    const items=await request('reminders/notices');
    const current=new Set();
    for(const notice of items){
        if(notice.delivery!=='В приложении')continue;
        const key=JSON.stringify([notice.time,notice.medicine,notice.delivery]);
        if(seenNotices && !seenNotices.has(key) && !current.has(key))pendingNotices.push(notice);
        current.add(key);
    }
    seenNotices=current;
    showNextNotice();
    $('notices').replaceChildren(...items.map(d=>node('p',showTime(d.time)+' · '+d.medicine+' · '+d.delivery)));
    empty($('notices'));
}
async function refresh(){
    const [visits,measurements,meals,reminders]=await Promise.all(['visits','measurements','meals','reminders'].map(p=>request(p)));
    readings=measurements;
    ['visits','measurements','meals','reminders'].forEach(id=>$(id).replaceChildren());
    for(const r of visits.sort((a,b)=>b.data.date.localeCompare(a.data.date))){
        const d=r.data,b=card($('visits'),d.date+' · '+d.doctor,d.note);
        if(d.attached){const link=node('a','Скачать PDF');link.href='/api/visits/'+r.id+'/pdf';b.append(link);}
        controls(b,'visits',r,$('visitForm'),d);
    }
    for(const r of reminders){
        const d=r.data,b=card($('reminders'),d.medicine,d.time.slice(0,5)+' · '+d.zone+' · '+d.start+' — '+d.end);
        controls(b,'reminders',r);
    }
    for(const r of measurements.sort((a,b)=>b.data.time.localeCompare(a.data.time))){
        const d=r.data,b=card($('measurements'),metrics[d.metric]+' · '+fmt(d.value),
            [showTime(d.time),d.context,outside(d)?'За заданным диапазоном':''].filter(Boolean).join(' · '));
        controls(b,'measurements',r,$('measureForm'),d);
    }
    foodRows=meals;
    renderDay();
    ['visits','measurements','reminders'].forEach(id=>empty($(id)));
    if(!$('monitor').hidden)redraw();
    await notices();
    $('summary').replaceChildren();$('print').hidden=true;invalidateAI();
}
function onSave(id,path,body){
    const f=$(id);
    f.onsubmit=handle(async event=>{
        event.preventDefault();
        const data=new FormData(f),payload=body(data);
        await request(path+(f.dataset.id?'?id='+f.dataset.id:''),'POST',payload);
        clearForm(f);await refresh();$('status').textContent='Запись сохранена.';
    });
    if(id!=='reminderForm')action(f,'Очистить',()=>clearForm(f));
}
const obj = form => Object.fromEntries(form);
function numbers(values,names){for(const name of names)values[name]=values[name]===''?null:Number(values[name]);return values;}
onSave('visitForm','visits',f=>f);
onSave('measureForm','measurements',f=>numbers(obj(f),['value','low','high']));
onSave('mealForm','meals',f=>{
    const values=obj(f);
    values.time=day+'T'+values.clock;
    delete values.clock;
    return numbers(values,['grams','kcal','protein','fat','carbs']);
});
onSave('reminderForm','reminders',f=>({...obj(f),zone:Intl.DateTimeFormat().resolvedOptions().timeZone}));
for(const [key,label] of Object.entries(metrics)){
    $('series').add(new Option(label,key));$('measureForm').elements.metric.add(new Option(label,key));
}
for(const name of Object.keys(catalog))$('catalog').append(new Option(name,name));
$('mealForm').elements.food.onchange=e=>{
    const values=catalog[e.target.value];if(values)$('mealForm').elements.source.value='Справочник';if(values)['kcal','protein','fat','carbs'].forEach((key,i)=>$('mealForm').elements[key].value=values[i]);preview();
};
$('series').onchange=redraw;
for(const button of document.querySelectorAll('[data-tab]'))button.onclick=()=>{
    for(const s of document.querySelectorAll('main section'))s.hidden=s.id!==button.dataset.tab;
    for(const b of document.querySelectorAll('[data-tab]'))b.setAttribute('aria-current',b===button?'page':'false');
    $('status').textContent='';
    if(button.dataset.tab==='monitor'){redraw();handle(loadWeek)();}
};
$('reportForm').onsubmit=handle(async event=>{
    event.preventDefault();
    const params=new URLSearchParams(new FormData(event.target));
    const data=await request('report?'+params),out=$('summary');
    reportCharts.forEach(c=>c.destroy());reportCharts=[];out.replaceChildren();
    out.append(node('h2',params.get('from')+' — '+params.get('to')));
    const group=(title,rows,render)=>{
        out.append(node('h3',title));if(!rows.length)out.append(node('p','Нет записей за период.'));
        for(const r of rows){
            const line=node('p',render(r.data));
            if(title==='Визиты'){
                const toggle=document.createElement('input');
                toggle.type='checkbox';toggle.checked=true;toggle.className='include';
                toggle.setAttribute('aria-label','Включить визит в печатную сводку');
                toggle.onchange=()=>line.classList.toggle('omit',!toggle.checked);
                line.prepend(toggle);
            }
            out.append(line);
        }
    };
    group('Визиты',data.visits,d=>d.date+' · '+d.doctor+' · '+d.note);
    group('Расписание лекарств',data.medicines,d=>d.medicine+' · '+d.time+' · '+d.zone);
    group('Измерения',data.measurements,d=>showTime(d.time)+' · '+metrics[d.metric]+' · '+fmt(d.value)+(outside(d)?' · За диапазоном':'')+' '+(d.context||''));
    for(const metric of new Set(data.measurements.map(r=>r.data.metric))){
        const plot=document.createElement('div'),canvas=document.createElement('canvas');
        plot.className='plot';plot.append(canvas);out.append(plot);reportCharts.push(draw(canvas,data.measurements,metric));
    }
    group('Приёмы пищи',data.meals,d=>showTime(d.portion.time)+' · '+d.portion.food+' · '+fmt(d.portion.grams)+' г · '+facts(d.totals));
    if(data.meals.length)out.append(node('strong','Всего за период · '+facts(total(data.meals))));
    invalidateAI(); reportPeriod=params.toString(); $('aiBox').hidden=false; $('print').hidden=false;
});
$('print').onclick=()=>window.print();
let day=today().slice(0,10),foodRows=[],reportPeriod='',aiVersion=0;
const nutrients=['kcal','protein','fat','carbs'];
const mealTypes={BREAKFAST:'Завтрак',LUNCH:'Обед',SNACK:'Полдник',DINNER:'Ужин',UNCLASSIFIED:'Без категории'};
const mealColors={BREAKFAST:'#c4872f',LUNCH:'#4d9269',SNACK:'#a3629c',DINNER:'#5c84bf',UNCLASSIFIED:'#89939b'};
const goalForm=$('nutritionGoalForm');
const adviceDialog=$('nutritionAdviceDialog');
let dailyGoal=null, goalLoad=0;

function showGoal(goal){
    dailyGoal=goal;
    for(const key of nutrients)goalForm.elements[key].value=goal?.[key]??'';
    $('nutritionAdvice').disabled=!goal;
    renderDay();
}

async function loadGoal(){
    const revision=++goalLoad;
    $('nutritionGoalStatus').textContent='';
    showGoal(null);
    try{
        const {goal}=await request('nutrition-goals/'+day);
        if(revision===goalLoad)showGoal(goal);
    }catch(error){
        if(revision===goalLoad)$('nutritionGoalStatus').textContent=error.message;
    }
}

goalForm.onsubmit=async event=>{
    event.preventDefault();
    const revision=++goalLoad;
    const button=goalForm.querySelector('button');
    button.disabled=true;
    $('nutritionGoalStatus').textContent='';
    try{
        const {goal}=await request('nutrition-goals/'+day,'PUT',numbers(obj(new FormData(goalForm)),nutrients));
        if(revision===goalLoad){
            showGoal(goal);
            $('nutritionGoalStatus').textContent='Цель сохранена';
        }
    }catch(error){
        if(revision===goalLoad)$('nutritionGoalStatus').textContent=error.message;
    }finally{
        button.disabled=false;
    }
};

$('nutritionAdvice').onclick=async()=>{
    const button=$('nutritionAdvice');
    const selectedDay=day;
    const output=$('nutritionAdviceText');
    button.disabled=true;
    $('nutritionAdviceDate').textContent=$('dayLabel').textContent;
    output.textContent='Подготовка советов…';
    adviceDialog.showModal();
    try{
        const {text}=await request('nutrition-goals/'+selectedDay+'/advice','POST');
        if(day===selectedDay)output.textContent=text;
    }catch(error){
        if(day===selectedDay)output.textContent=error.message;
    }finally{
        button.disabled=!dailyGoal;
    }
};
function preview(){
    const f=$('mealForm').elements;
    $('portionPreview').textContent=nutrients.every(k=>f[k].value!=='') && +f.grams.value>0
        ? (f.source.value?f.source.value+' · ':'')+'На порцию: '+facts(nutrients.map(k=>+f[k].value*f.grams.value/100)) : '';
}
$('mealForm').addEventListener('input',preview);
function renderDay(){
    const date=new Date(day+'T12:00');
    $('dayLabel').textContent=date.toLocaleDateString('ru-RU',{weekday:'short',day:'numeric',month:'long',year:'numeric'});
    const items=foodRows.filter(r=>r.data.portion.time.startsWith(day)).sort((a,b)=>a.data.portion.time.localeCompare(b.data.portion.time));
    const sums=total(items);
    const groups=Object.entries(mealTypes).map(([type,label])=>{
        const rows=items.filter(row=>(row.data.portion.mealType||'UNCLASSIFIED')===type);
        return {type,label,rows,totals:total(rows)};
    });
    $('nutritionTotals').replaceChildren(...['Энергия','Белки','Жиры','Углеводы'].map((name,i)=>{
        const cell=node('div',''),unit=i?' г':' ккал',target=dailyGoal?.[nutrients[i]];
        const ring=node('span',''),center=node('span','');
        ring.className='nutrient-ring';
        center.className='nutrient-ring-center';
        const scale=Math.max(target||0,sums[i]);
        let end=0;
        const sectors=groups.flatMap(group=>{
            if(!group.totals[i] || !scale)return [];
            const start=end;
            end=Math.min(100,end+100*group.totals[i]/scale);
            return [mealColors[group.type]+' '+start+'% '+end+'%'];
        });
        if(sectors.length)ring.style.background='conic-gradient('+[...sectors,'#e1e9e3 '+end+'% 100%'].join(',')+')';
        center.append(node('strong',fmt(sums[i])),node('small',unit.trim()));
        ring.append(center);
        cell.append(node('small',name),ring);
        if(dailyGoal){
            const difference=target-sums[i];
            cell.append(node('small','Цель '+fmt(target)+unit),
                node('small',difference<0?'Сверх цели '+fmt(-difference)+unit:'Осталось '+fmt(difference)+unit));
        }
        return cell;
    }));
    $('nutritionLegend').replaceChildren(...groups.filter(group=>group.rows.length).map(group=>{
        const label=node('span',group.label);
        label.style.setProperty('--meal-color',mealColors[group.type]);
        return label;
    }));
    const out=$('meals');out.replaceChildren();
    if(!items.length){out.append(node('p','За этот день пока нет приёмов пищи.'));return;}
    for(const {type,label,rows,totals} of groups){
        if(!rows.length)continue;
        const block=node('div','');
        block.className='meal-group';
        block.dataset.mealType=type;
        block.append(node('h3',label),node('p',facts(totals)),mealTable(rows));
        out.append(block);
    }
}
function mealTable(items){
    const table=node('table',''),head=table.createTHead().insertRow(),body=table.createTBody();
    for(const text of ['Время','Блюдо','Порция','Ккал','Б, г','Ж, г','У, г','Действия'])head.append(node('th',text));
    for(const row of items){
        const d=row.data.portion,tr=body.insertRow();
        for(const value of [d.time.slice(11,16),d.food,fmt(d.grams)+' г',...row.data.totals.map(fmt)])tr.insertCell().textContent=value;
        if(d.source)tr.cells[1].append(node('small',d.source));
        controls(tr.insertCell(),'meals',row,$('mealForm'),{...d,mealType:d.mealType||'',clock:d.time.slice(11,16)});
    }
    return table;
}
function changeDay(offset){
    const value=offset===0?new Date():new Date(day+'T12:00');
    value.setDate(value.getDate()+offset);
    day=today(value).slice(0,10);clearForm($('mealForm'));loadGoal();
}
$('prevDay').onclick=()=>changeDay(-1);$('nextDay').onclick=()=>changeDay(1);$('goToday').onclick=()=>changeDay(0);
for(const btn of document.querySelectorAll('[data-mode]'))btn.onclick=()=>{
    for(const b of document.querySelectorAll('[data-mode]'))b.setAttribute('aria-pressed',String(b===btn));
    $('searchBox').hidden=btn.dataset.mode!=='search';$('describeBox').hidden=btn.dataset.mode!=='describe';
};
document.querySelector('[data-mode]').click();
function applyFood(food,source){
    const form=$('mealForm');
    for(const key of ['food','grams',...nutrients])form.elements[key].value=food[key];
    form.elements.source.value=source;preview();form.elements.grams.focus();
}
async function busy(button,output,task){
    button.disabled=true;output.textContent='Загрузка…';
    try{await task();}catch(e){output.textContent=e.message;}finally{button.disabled=false;}
}
$('searchBox').onsubmit=async e=>{
    e.preventDefault();const out=$('matches');
    await busy(e.submitter,out,async()=>{
        const foods=await request('providers/products?q='+encodeURIComponent($('query').value.trim()));
        out.textContent=foods.length?'':'Продукт с полным КБЖУ не найден. Можно ввести данные с этикетки.';
        for(const food of foods)action(out,food.food+' · '+fmt(food.kcal)+' ккал / 100 г',()=>applyFood(food,'Open Food Facts'));
    });
};
$('describeBox').onsubmit=async e=>{
    e.preventDefault();const out=$('estimateStatus');
    await busy(e.submitter,out,async()=>{
        const estimate=await request('providers/estimate','POST',{text:$('description').value});
        applyFood(estimate,'Оценка GigaChat');out.textContent='Черновик готов. Проверьте значения в форме.';
    });
};
function invalidateAI(){aiVersion++;reportPeriod='';$('aiBox').hidden=true;$('aiText').textContent='';}
$('reportForm').addEventListener('input',invalidateAI);
for(const b of document.querySelectorAll('[data-days]'))b.onclick=()=>{
    const f=$('reportForm'),start=new Date();
    start.setDate(start.getDate()-Number(b.dataset.days)+1);
    f.elements.from.value=formatDate(today(start).slice(0,10));f.elements.to.value=formatDate(today().slice(0,10));
    for(const input of f.querySelectorAll('[data-date]'))input.setCustomValidity('');
    f.requestSubmit();
};
$('aiSummary').onclick=async()=>{
    const version=aiVersion,button=$('aiSummary');button.disabled=true;$('aiText').textContent='Подготовка обзора…';
    try{const answer=await request('providers/summary?'+reportPeriod,'POST');if(version===aiVersion)$('aiText').textContent=answer.text;}
    catch(e){if(version===aiVersion)$('aiText').textContent=e.message;}finally{button.disabled=false;}
};
const activityLabels={DOCTOR:'Приём у врача',RUNNING:'Бег',GYM:'Спортзал',SWIMMING:'Плавание',OTHER:'Другая тренировка'};
const weekForm=$('weekForm');
let planDay=today().slice(0,10),weekRows=[],weekRevision=0,workoutRevision=0;

function offsetDate(date,offset){
    const value=new Date(date+'T12:00');
    value.setDate(value.getDate()+offset);
    return today(value).slice(0,10);
}
function monday(date){
    const weekday=new Date(date+'T12:00').getDay();
    return offsetDate(date,-((weekday+6)%7));
}
function updateWorkoutFields(){
    const time=planDay+'T'+weekForm.elements.clock.value;
    $('workoutEnergy').hidden=weekForm.elements.activity.value==='DOCTOR'||time>today();
}
function resetWeekForm(){
    workoutRevision++;
    weekForm.reset();
    delete weekForm.dataset.id;
    $('workoutStatus').textContent='';
    updateWorkoutFields();
}
function renderWeek(){
    const start=monday(planDay),end=offsetDate(start,6);
    $('weekLabel').textContent=formatDate(start)+' — '+formatDate(end);
    $('weekDays').replaceChildren(...Array.from({length:7},(_,i)=>{
        const date=offsetDate(start,i),local=new Date(date+'T12:00');
        const button=node('button','');
        button.type='button';
        button.setAttribute('aria-pressed',String(date===planDay));
        button.setAttribute('aria-label',local.toLocaleDateString('ru-RU',{dateStyle:'full'}));
        if(date===today().slice(0,10))button.setAttribute('aria-current','date');
        const count=weekRows.filter(row=>row.data.time.startsWith(date)).length;
        button.append(node('small',local.toLocaleDateString('ru-RU',{weekday:'short'})),node('strong',String(local.getDate())));
        if(count)button.append(node('small',String(count)));
        button.onclick=()=>{planDay=date;resetWeekForm();renderWeek();};
        return button;
    }));
    const entries=$('weekEntries');
    entries.replaceChildren();
    const rows=weekRows.filter(row=>row.data.time.startsWith(planDay)).sort((a,b)=>a.data.time.localeCompare(b.data.time));
    if(!rows.length)entries.append(node('p','На этот день ничего не запланировано.'));
    for(const row of rows){
        const data=row.data;
        const description=[activityLabels[data.activity],data.calories==null?'':fmt(data.calories)+' ккал'].filter(Boolean).join(' · ');
        const item=card(entries,data.time.slice(11,16)+' · '+(data.title||activityLabels[data.activity]),description);
        action(item,'Изменить',()=>{
            resetWeekForm();
            edit(weekForm,row.id,{...data,clock:data.time.slice(11,16)});
            updateWorkoutFields();
        });
        action(item,'Удалить',async()=>{
            if(!confirm('Удалить событие?'))return;
            await request('weekly-plan/'+row.id,'DELETE');
            if(weekForm.dataset.id===row.id)resetWeekForm();
            await loadWeek();
        });
    }
}
async function loadWeek(){
    const revision=++weekRevision;
    const rows=await request('weekly-plan?from='+monday(planDay));
    if(revision===weekRevision){weekRows=rows;renderWeek();}
}
function navigateWeek(offset){
    planDay=offset?offsetDate(planDay,offset):today().slice(0,10);
    weekRows=[];
    resetWeekForm();
    renderWeek();
    return loadWeek();
}
$('weekPrev').onclick=handle(()=>navigateWeek(-7));
$('weekNext').onclick=handle(()=>navigateWeek(7));
$('weekToday').onclick=handle(()=>navigateWeek(0));
$('resetWeekForm').onclick=resetWeekForm;
weekForm.elements.activity.onchange=updateWorkoutFields;
weekForm.elements.clock.onchange=updateWorkoutFields;
weekForm.onsubmit=handle(async event=>{
    event.preventDefault();
    updateWorkoutFields();
    const {activity,clock,title,calories}=obj(new FormData(weekForm));
    const editing=weekForm.dataset.id;
    const payload={activity,title,time:planDay+'T'+clock,zone:Intl.DateTimeFormat().resolvedOptions().timeZone,
        calories:!$('workoutEnergy').hidden&&calories?Number(calories):null};
    await request('weekly-plan'+(editing?'?id='+editing:''),'POST',payload);
    resetWeekForm();
    await loadWeek();
});
$('estimateWorkout').onclick=async()=>{
    const text=$('workoutDescription').value.trim();
    const status=$('workoutStatus'),button=$('estimateWorkout'),revision=++workoutRevision;
    if(!text){status.textContent='Опишите тренировку.';return;}
    button.disabled=true;
    status.textContent='GigaChat оценивает расход…';
    try{
        const {calories}=await request('weekly-plan/estimate','POST',{text});
        if(revision===workoutRevision&&!$('workoutEnergy').hidden){
            weekForm.elements.calories.value=calories;
            status.textContent='Приблизительная оценка. Проверьте и сохраните запись.';
        }
    }catch(error){
        if(revision===workoutRevision)status.textContent=error.message;
    }finally{
        button.disabled=false;
    }
};
resetWeekForm();
document.querySelectorAll('section form').forEach(defaults);
const monthAgo=new Date();monthAgo.setDate(monthAgo.getDate()-30);
$('reportForm').elements.from.value=formatDate(today(monthAgo).slice(0,10));
document.querySelector('[data-tab=food]').click();
request('reminders/channel').then(showNotificationChannel)
    .catch(error=>{notificationChannelStatus.textContent=error.message;});
loadGoal();
handle(refresh)();
setInterval(handle(notices),15000);
