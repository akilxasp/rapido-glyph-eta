import React, {useMemo,useSyncExternalStore} from "react";
import {createRoot} from "react-dom/client";
import {DotMatrix} from "./vendor/dot-matrix";
let display={value:"--",mode:"idle"};
const listeners=new Set();
const subscribe=(fn)=>{listeners.add(fn);return ()=>listeners.delete(fn)};
const getDisplay=()=>display;
window.setDisplay=(value,mode)=>{
  if(!/^(?:[0-9]{1,3}|--)$/.test(value)||!["live","demo","idle"].includes(mode))return false;
  if(value!==display.value||mode!==display.mode){display={value,mode};for(const fn of listeners)fn()}
  return true;
};
const lattice={cols:21,rows:11};
const look={floor:0,glow:0,morph:"none",speed:0};
function Display(){
  const {value}=useSyncExternalStore(subscribe,getDisplay);
  const scene=useMemo(()=>({duration:1000,once:true,light:{op:"text",text:value,font:"5x7"}}),[value]);
  return <DotMatrix pattern={scene} lattice={lattice} size={144} look={look}
    color="#f2f2f2" aria-hidden="true"/>;
}
createRoot(document.getElementById("root")).render(<Display/>);
