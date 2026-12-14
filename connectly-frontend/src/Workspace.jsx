import {useReducer} from 'react'
import {Routes,Route,NavLink,Link} from 'react-router-dom'
import {MessagesSquare,UsersRound,Inbox,LogOut} from 'lucide-react'
import {Brand,Art} from './Brand'
import {People,Requests} from './People'
import {Avatar} from './ui'
import {logout} from './api'

export default function Workspace({user}){
 const [rev,refresh]=useReducer(n=>n+1,0)
 return <main className="workspace">
 <nav><Brand/>{[['/',MessagesSquare,'Messages'],['/search',UsersRound,'Find people'],['/requests',Inbox,'Requests']].map(([path,Icon,label])=><NavLink key={path} to={path} title={label} aria-label={label}><Icon size={23}/></NavLink>)}
 <div className="self" title={'@'+user.username}><Avatar person={user}/></div>
 <button aria-label="Sign out" title="Sign out" onClick={()=>logout()}><LogOut size={21}/></button></nav>
 <aside><Routes>
 <Route path="search" element={<People/>}/>
 <Route path="requests" element={<Requests rev={rev} refresh={refresh}/>}/>
 <Route path="*" element={<h2>Messages</h2>}/>
 </Routes></aside>
 <section className="room"><Welcome user={user}/></section>
 </main>
}
function Welcome({user}){
return <div className="welcome"><Art/><h2>Hi, {user.displayName}</h2><p>Pick a conversation or find someone to chat with.</p><Link className="btn btn-primary" to="/search"><UsersRound size={18}/>Find people</Link></div>
}
