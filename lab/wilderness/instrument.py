"""Install an experiment only into a disposable lab copy of the bridge."""
from pathlib import Path
import sys
p = Path(sys.argv[1]).resolve()
assert p.parent.name == "src" and (p.parents[1]/"workshop.lab").is_file()
s = p.read_text()
def insert(marker, code):
    global s
    assert s.count(marker) == 1
    s = s.replace(marker, marker + "\n" + code)
insert("public void onEnable() {", "        expedition=new Expedition(this);")
insert("    private boolean lab;", "    private Expedition expedition;\n    boolean projectWork(){return expedition.active&&(expedition.mission==null||expedition.mission.building);}")
insert("        if (a.length==0) return false;", """
        if(lab && !(s instanceof Player) && a[0].equals("expedition")){expedition.spawn();return true;}
        if(lab && !(s instanceof Player) && a[0].equals("trek")){expedition.start();return true;}""")
insert("    private void act(String n,Player p) {", "        if(lab && expedition.active && (expedition.mission==null || !expedition.mission.bridge(n)))return;")
insert("            var item=event.getItem();", """
            if(lab && expedition.active && item.getOwner()==null &&
                expedition.wanted.contains(item.getItemStack().getType()))return;""")
p.write_text(s)
# The default gear loop converts every log to boards. Keep the project's
# unprocessed logs intact once the toolmaker has a working stack of boards.
gear = p.with_name("Gear.java")
code = gear.read_text()
marker = 'for(ItemStack i:inv.getStorageContents())if(i!=null && i.getType().name().endsWith("_LOG")'
assert code.count(marker) == 1
code=code.replace(marker,'if(!plugin.projectWork()||boards(p).size()<16)'+marker)
# The project foreman reserves ore for the shared furnaces.
marker="int bars=bag.plain(IRON_INGOT),missing=bag.cost(false)-bars;"
assert code.count(marker)==1
code=code.replace(marker, 'if(plugin.projectWork()&&bag.plain(RAW_IRON)>0){if(bag.workingPicks()>0)return request("iron","project quarry");if(bag.plain(COBBLESTONE)>=3)return tools(p,wood,true);}\n        '+marker)
gear.write_text(code)
