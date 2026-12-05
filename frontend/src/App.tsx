import { BrowserRouter, NavLink, Route, Routes } from 'react-router-dom'
import CandidatePortal from './pages/CandidatePortal'
import AdminDashboard from './pages/AdminDashboard'
import HelpdeskPage from './pages/HelpdeskPage'
import DepartmentPortal from './pages/DepartmentPortal'
import './App.css'

function App() {
  return (
    <BrowserRouter>
      <nav className="app-nav">
        <NavLink to="/" end className={({ isActive }) => navLinkClass(isActive)}>
          Candidate Portal
        </NavLink>
        <NavLink to="/admin" className={({ isActive }) => navLinkClass(isActive)}>
          Admin Dashboard
        </NavLink>
        <NavLink to="/helpdesk" className={({ isActive }) => navLinkClass(isActive)}>
          Helpdesk
        </NavLink>
        <NavLink to="/department" className={({ isActive }) => navLinkClass(isActive)}>
          Department Portal
        </NavLink>
      </nav>
      <Routes>
        <Route path="/" element={<CandidatePortal />} />
        <Route path="/admin" element={<AdminDashboard />} />
        <Route path="/helpdesk" element={<HelpdeskPage />} />
        <Route path="/department" element={<DepartmentPortal />} />
      </Routes>
    </BrowserRouter>
  )
}

function navLinkClass(isActive: boolean): string {
  return isActive ? 'app-nav__link app-nav__link--active' : 'app-nav__link'
}

export default App
