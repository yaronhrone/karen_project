import React, { useContext, useState } from 'react'
import { fetchCurrentUser, loging, loginWithGoogle } from '../../service/apiService';
import { mergeGuestDataToAccount } from '../../service/mergeGuestData';
import UserContext from '../../contexts/UserContext';
import { cartContext } from '../../contexts/CartContext';
import { FavoriteContext } from '../../contexts/FavoriteContext';
import { Link, useNavigate } from 'react-router-dom';
import { GoogleLogin } from '@react-oauth/google';
import './Login.css'
import VisibilityIcon from '@mui/icons-material/Visibility';
import VisibilityOffIcon from '@mui/icons-material/VisibilityOff';
function Login() {
    const [email, setEmail] = useState('');
    const [password, setPassword] = useState('');
    const { updateCurrentUserContext } = useContext(UserContext);
    const { cartItems, clearCart, addToCart, cartBoxes, addBox } = useContext(cartContext);
    const { favorites, clearFavorites } = useContext(FavoriteContext);
    const [error, setError] = useState('');
    const native = useNavigate();

    const goToHomeAfterLogin = async () => {
        const { data } = await fetchCurrentUser();
        updateCurrentUserContext(data);
        // Carry over whatever this person built up as a guest (cart +
        // favorites) onto the account they just logged into, instead of
        // leaving it stranded in localStorage.
        const hadGuestCart = await mergeGuestDataToAccount(cartItems, favorites, { clearCart, clearFavorites, addToCart, boxes: cartBoxes, addBox });
        setTimeout(() => {
            native(hadGuestCart ? '/order' : '/');
        }, 200);
    }

    const handleSubmit = async (e) => {
        e.preventDefault();
        if (!email || !password) {
            setError('יש למלא את כל השדות');
            setTimeout(() => {
                setError('');
            }, 5000)
            return;
        }
        try {
            await loging({ email: email, password: password });
            await goToHomeAfterLogin();
        } catch (err) {
            // 429: too many wrong passwords - the server's message says how long to wait.
            if (err.response?.status === 429 && typeof err.response.data === 'string') {
                setError(err.response.data);
            } else {
                setError('אימייל או סיסמה שגויים');
            }

        }
    }
    const handleGoogleLogin = async (credentialResponse) => {
        try {
            await loginWithGoogle(credentialResponse.credential);
            await goToHomeAfterLogin();
        } catch (err) {
            setError('ההתחברות עם גוגל נכשלה, נסו שוב');
        }
    }
    const [showPassword, setShowPassword] = useState(false);
    const togglePasswordVisibility = () => {
        setShowPassword(!showPassword);
    }
    return (
        <div className='container_login' dir='rtl'>
            <h2>כניסה</h2>
            {error && <p className='login-error' role='alert'>{error}</p>}
            <form className='formLogin' onSubmit={handleSubmit}>
                <input type="text" name="email" autoComplete="email" onChange={(e) => setEmail(e.target.value)} placeholder='אימייל' />

                <div className='password-field'>
                    <input type={showPassword ? 'text' : 'password'} placeholder="סיסמה" name='password' autoComplete="current-password"
                        value={password} onChange={(e) => setPassword(e.target.value)} />
                    <button type='button' className='password-toggle' onClick={togglePasswordVisibility}
                        aria-label={showPassword ? 'הסתרת הסיסמה' : 'הצגת הסיסמה'}>
                        {showPassword ? <VisibilityIcon style={{ fontSize: "20px" }} /> : <VisibilityOffIcon style={{ fontSize: "20px" }} />}
                    </button>
                </div>

                <button type="submit" className='btnLogin'>כניסה</button>
            </form>
            <Link to="/forgot-password" style={{ marginTop: "0.75rem", color: "var(--color-accent)" }}>שכחתי סיסמה?</Link>
            <div style={{ marginTop: "1rem" }}>
                <GoogleLogin locale="he" onSuccess={handleGoogleLogin} onError={() => setError('ההתחברות עם גוגל נכשלה, נסו שוב')} />
            </div>

        </div>
    )
}

export default Login