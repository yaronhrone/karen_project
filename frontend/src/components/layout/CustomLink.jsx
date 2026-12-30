import React from 'react'
import { Link, useMatch, useResolvedPath } from 'react-router-dom'
import './CustomLink.css'
const CustomLink = ({to, children, className = "", ...rest}) => {
    const {pathname} = useResolvedPath(to);
    const isActive = useMatch({path: pathname, end: true});
  return (
    <Link to={to} {...rest} className={`custom-link ${isActive ? "active" : ""} ${className}`.trim()}>
        {children}
    </Link>
  )
}

export default CustomLink