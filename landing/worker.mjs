import page from './page.html';

const origin = 'https://wabe.pixelgig.top';
const issuer = 'https://token.actions.githubusercontent.com';
const repo = 'pixelgig/Wabe';
const headers = {'User-Agent':'Wabe-Landing','Accept':'application/vnd.github+json'};
const decode = s => Uint8Array.from(atob(s.replace(/-/g,'+').replace(/_/g,'/')), c=>c.charCodeAt(0));
const parse = s => JSON.parse(new TextDecoder().decode(decode(s)));

export async function authenticate(request) {
  const token = request.headers.get('Authorization')?.match(/^Bearer ([\w.-]+)$/)?.[1];
  if (!token || token.length>16000 || token.split('.').length!==3) return false;
  const [head,data,signature] = token.split('.');
  const h=parse(head), claims=parse(data), now=Date.now()/1000;
  if (h.alg!=='RS256' || claims.iss!==issuer || claims.aud!==origin ||
      claims.repository!==repo || String(claims.repository_id)!=='1514464814' ||
      !['release','workflow_dispatch'].includes(claims.event_name) ||
      claims.workflow_ref!==repo+'/.github/workflows/landing.yml@'+claims.ref ||
      !Number.isFinite(claims.exp) || claims.exp<=now || claims.nbf>now+30) return false;
  const res=await fetch(issuer+'/.well-known/jwks',{cf:{cacheTtl:1800,cacheEverything:true}});
  const jwk=(await res.json()).keys.find(k=>k.kid===h.kid && k.kty==='RSA');
  if(!jwk) return false;
  const key=await crypto.subtle.importKey('jwk',jwk,{name:'RSASSA-PKCS1-v1_5',hash:'SHA-256'},false,['verify']);
  return crypto.subtle.verify('RSASSA-PKCS1-v1_5',key,decode(signature),new TextEncoder().encode(head+'.'+data));
}

export function selectRelease(list) {
  const releases=list.filter(r=>!r.draft && r.published_at)
    .sort((a,b)=>Date.parse(b.published_at)-Date.parse(a.published_at));
  for (const r of releases) {
    const assets=(r.assets||[]).filter(a=>a.state==='uploaded' && /\.apk$/i.test(a.name)
      && a.browser_download_url.startsWith('https://github.com/'+repo+'/releases/download/'));
    const apk=assets.find(a=>/universal/i.test(a.name)) || assets.find(a=>!/(arm64|armeabi|x86|debug)/i.test(a.name)) || assets[0];
    // Some releases distribute an APK from a pinned commit instead of an attachment.
    const raw=r.body?.match(/https:\/\/raw\.githubusercontent\.com\/pixelgig\/Wabe\/[a-f0-9]{40}\/[\w.%+/-]+\.apk\b/i)?.[0];
    if(apk || raw) return {tag:r.tag_name,url:apk?.browser_download_url || raw,
      notes:'https://github.com/'+repo+'/releases/tag/'+encodeURIComponent(r.tag_name),
      preview:r.prerelease,checked:Date.now()};
  }
  throw Error('No installable releases');
}

async function refresh(env) {
  const response=await fetch('https://api.github.com/repos/'+repo+'/releases?per_page=30',{headers,signal:AbortSignal.timeout(6000)});
  if(!response.ok) throw Error('Release list HTTP '+response.status);
  const latest=selectRelease(await response.json());
  await env.RELEASES.put('latest',JSON.stringify(latest));
  return latest;
}
const fallback={tag:'v0.1.0-alpha03',preview:true,notes:'https://github.com/pixelgig/Wabe/releases/tag/v0.1.0-alpha03',
  url:'https://raw.githubusercontent.com/pixelgig/Wabe/67349d1178944350c446a00ce9865f20d2929137/Wabe-0.1.0-alpha03.apk'};
let pending;
async function current(env,ctx) {
  const saved=await env.RELEASES.get('latest','json');
  if(!saved || Date.now()-saved.checked>300000){
    pending ??= refresh(env).catch(e=>{console.warn(e.message);return saved||fallback}).finally(()=>pending=null);
    if(!saved) return pending;
    ctx.waitUntil(pending);
  }
  return saved;
}
export default {
  async fetch(request,env,ctx){
    const path=new URL(request.url).pathname;
    if(path==='/github-release'){
      if(request.method!=='POST') return new Response(null,{status:405});
      if(!await authenticate(request).catch(()=>false)) return new Response('Unauthorized',{status:401});
      try { return Response.json(await refresh(env)) }
      catch(e){return new Response(e.message,{status:503})}
    }
    if(!['GET','HEAD'].includes(request.method)) return new Response(null,{status:405});
    if(!['/','/download','/release.json'].includes(path)) return new Response('Not found',{status:404});
    const release=await current(env,ctx);
    const common={'Cache-Control':'no-store','X-Content-Type-Options':'nosniff','Referrer-Policy':'no-referrer','X-Frame-Options':'DENY'};
    if(path==='/download') return new Response(null,{status:302,headers:{...common,Location:release.url}});
    if(path==='/release.json') return Response.json(release,{headers:common});
    const html=page.replaceAll('%%VERSION%%',()=>release.tag.replace(/[^a-zA-Z0-9.+_-]/g,'')+(release.preview?' · Preview':''))
      .replaceAll('%%NOTES%%',()=>release.notes);
    return new Response(html,{headers:{...common,'Content-Type':'text/html; charset=utf-8',
      'Content-Security-Policy':"default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; img-src data:; base-uri 'none'; frame-ancestors 'none'"}})
  }
};
