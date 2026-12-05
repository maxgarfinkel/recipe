import { Route, Routes } from 'react-router-dom';
import Header from './Header.tsx';
import RecipeEditorPage from './recipe/RecipeEditorPage.tsx';
import RecipeMenu from './recipe/RecipeMenu.tsx';
import RecipePage from './recipe/RecipePage.tsx';
import ImportRecipePage from './recipe/importing/ImportRecipePage.tsx';
import ManageIngredientsPage from './Ingredient/ManageIngredientsPage.tsx';
import { ToastProvider } from './context/ToastContext.tsx';
import { ProtectedRoute } from './auth/ProtectedRoute.tsx';
import { AuthInterceptor } from './auth/AuthInterceptor.tsx';

/** The app behind login. Needs a router and an auth provider above it (see main.tsx). */
function App() {
    return (
        <ToastProvider>
            <AuthInterceptor />
            <ProtectedRoute>
                <Header />
                <div className="md:container mx-auto">
                    <Routes>
                        <Route path="" element={<RecipeMenu />} />
                        <Route path="/new-recipe" element={<RecipeEditorPage />} />
                        <Route path="/recipe/:id/edit" element={<RecipeEditorPage />} />
                        <Route path="/manage-ingredients" element={<ManageIngredientsPage />} />
                        <Route path="/recipe/:id" element={<RecipePage />} />
                        <Route path="/import-recipe" element={<ImportRecipePage />} />
                    </Routes>
                </div>
            </ProtectedRoute>
        </ToastProvider>
    );
}

export default App;
