import MainNavigation from "./MainNavigation";

function Layout(props) {
    return(
        <div>
            <MainNavigation localUser={props.localUser}/>
            <main>{props.children}</main>
        </div>
    );
}

export default Layout;