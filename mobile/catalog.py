import sys, pathlib, re
sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]))
import tviptv as tv

channels = {}
for path in sys.argv[2:]:
    for e in tv.parse_m3u(pathlib.Path(path).read_text()):
        url = e['url']
        if re.search(r'XXX|Adult|NSFW',str(e),re.I) or tv.is_blocked(e) or not url.startswith('https://') or e['opts']:
            continue
        name = re.sub(r'\s*[\[(].*','',e['name']).strip()
        key = e['attrs'].get('tvg-id','').split('@')[0] or name
        if key not in channels:
            channels[key] = (name,[])
        urls = channels[key][1]
        if url not in urls:
            urls.append(url)
with open(sys.argv[1],'w') as f:
    print('#EXTM3U',file=f)
    for k,(name,urls) in channels.items():
        for u in urls:
            print(f'#EXTINF:-1 tvg-id="{k}",{name}\n{u}',file=f)
print(len(channels),sum(len(u)>1 for n,u in channels.values()))
print([n for n,u in channels.values() if len(u)>1])
