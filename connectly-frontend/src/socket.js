import {Client} from '@stomp/stompjs'
import {useCallback,useEffect,useRef,useState} from 'react'
import {access} from './api'

export function useChatSocket(refresh){
 const socket=useRef(),listeners=useRef(new Set())
 const [online,setOnline]=useState({}),[connected,setConnected]=useState(false)
 const [failure,fail]=useState('')
 const publish=useCallback((action,payload)=>{
 const client=socket.current
 if(!client?.connected)return false
 try{client.publish({destination:'/app/chat.'+action,headers:{'content-type':'application/json'},body:JSON.stringify(payload)});return true}
 catch{return false}
 },[])
 const subscribe=useCallback(fn=>{listeners.current.add(fn);return ()=>listeners.current.delete(fn)},[])
 useEffect(()=>{
 let live=true
 const url=new URL('/ws',window.location.href)
 url.protocol=location.protocol==='https:'?'wss:':'ws:'
 const client=new Client({brokerURL:url.href,reconnectDelay:2500,connectionTimeout:10000,debug:()=>{}})
 socket.current=client
 client.beforeConnect=async()=>{
 try{client.connectHeaders={Authorization:'Bearer '+await access()}}
 catch{void client.deactivate()}
 }
 client.onConnect=()=>{
 if(!live)return
 for(const queue of ['messages','acks','errors','typing','presence','receipts']){
 client.subscribe('/user/queue/'+queue,frame=>{
 if(!live)return
 const item=JSON.parse(frame.body)
 if(queue==='presence')setOnline(old=>({...old,[item.userId]:item.online}))
 if(queue==='errors')fail(item.message)
 if(queue==='messages')publish('delivered',{messageId:item.id})
 if(queue==='messages'||queue==='acks')refresh()
 listeners.current.forEach(fn=>fn(queue,item))
 })
 }
 setConnected(true);refresh()
 }
 client.onWebSocketClose=()=>{if(live){setConnected(false);setOnline({})}}
 client.activate()
 return ()=>{live=false;socket.current=null;void client.deactivate()}
 },[publish,refresh])
 return {online,connected,publish,subscribe,failure,fail}
}
